package com.pipeline.backup;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.errors.WakeupException;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Service
public class BackupWorker implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(BackupWorker.class);

    private final BackupProperties properties;
    private final JoinRecordMapper recordMapper;
    private final BackupRepository repository;
    private final String bootstrapServers;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final Object lifecycleMonitor = new Object();
    private final List<BackupRow> buffer = new ArrayList<>();

    private volatile KafkaConsumer<String, String> consumer;
    private volatile Thread workerThread;
    private volatile boolean pendingCommit;
    private long lastFlushAtMs;

    public BackupWorker(
            BackupProperties properties,
            JoinRecordMapper recordMapper,
            BackupRepository repository,
            @Value("${spring.kafka.bootstrap-servers:kafka:9092}") String bootstrapServers) {
        this.properties = properties;
        this.recordMapper = recordMapper;
        this.repository = repository;
        this.bootstrapServers = bootstrapServers;
    }

    @Override
    public void start() {
        synchronized (lifecycleMonitor) {
            if (!running.compareAndSet(false, true)) {
                return;
            }

            properties.validate();
            workerThread = new Thread(this::runLoop, "backup-service-worker");
            workerThread.setDaemon(false);
            workerThread.start();
        }
    }

    @Override
    public void stop() {
        stopWorker();
    }

    @Override
    public void stop(Runnable callback) {
        try {
            stopWorker();
        } finally {
            callback.run();
        }
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    @Override
    public boolean isAutoStartup() {
        return true;
    }

    @Override
    public int getPhase() {
        return 0;
    }

    private void stopWorker() {
        synchronized (lifecycleMonitor) {
            if (!running.compareAndSet(true, false)) {
                return;
            }

            KafkaConsumer<String, String> currentConsumer = consumer;
            if (currentConsumer != null) {
                currentConsumer.wakeup();
            }

            Thread currentThread = workerThread;
            if (currentThread != null && currentThread.isAlive()) {
                try {
                    currentThread.join(Duration.ofSeconds(10).toMillis());
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    private void runLoop() {
        waitUntilTableReady();
        if (!running.get()) {
            return;
        }
        lastFlushAtMs = System.currentTimeMillis();

        KafkaConsumer<String, String> kafkaConsumer = null;
        try {
            kafkaConsumer = new KafkaConsumer<>(consumerProperties());
            consumer = kafkaConsumer;
            kafkaConsumer.subscribe(List.of(properties.getTopic()));

            log.info("Backup service started. topic={}, groupId={}, table={}, batchSize={}, flushIntervalMs={}",
                    properties.getTopic(),
                    properties.getGroupId(),
                    repository.tableName(),
                    properties.getBatchSize(),
                    properties.getFlushIntervalMs());

            while (running.get()) {
                if (pendingCommit && shouldFlush()) {
                    if (!tryFlushAndCommit(kafkaConsumer)) {
                        sleep(properties.getFlushRetryBackoffMs());
                        continue;
                    }
                }

                ConsumerRecords<String, String> records =
                        kafkaConsumer.poll(Duration.ofMillis(properties.getPollTimeoutMs()));

                for (ConsumerRecord<String, String> record : records) {
                    handleRecord(record);
                }

                if (pendingCommit && shouldFlush()) {
                    if (!tryFlushAndCommit(kafkaConsumer)) {
                        sleep(properties.getFlushRetryBackoffMs());
                    }
                }
            }
        } catch (WakeupException ex) {
            if (running.get()) {
                log.warn("Backup service Kafka consumer woke unexpectedly", ex);
            }
        } catch (Exception ex) {
            if (running.get()) {
                log.error("Backup service stopped by unexpected error", ex);
            }
        } finally {
            tryFinalFlush(kafkaConsumer);
            if (kafkaConsumer != null) {
                kafkaConsumer.close();
            }
            consumer = null;
            running.set(false);
            log.info("Backup service stopped");
        }
    }

    private void waitUntilTableReady() {
        while (running.get()) {
            try {
                repository.ensureTable();
                log.info("Ensured backup table exists. table={}", repository.tableName());
                return;
            } catch (DataAccessException ex) {
                log.warn("Postgres is not ready for backup service. retryBackoffMs={}, error={}",
                        properties.getFlushRetryBackoffMs(),
                        ex.getMessage());
                sleep(properties.getFlushRetryBackoffMs());
            }
        }
    }

    private void handleRecord(ConsumerRecord<String, String> record) {
        pendingCommit = true;

        try {
            buffer.add(recordMapper.toRow(record.value()));
        } catch (Exception ex) {
            log.warn("Skipping malformed join record. topic={}, partition={}, offset={}, error={}",
                    record.topic(),
                    record.partition(),
                    record.offset(),
                    ex.getMessage());
        }
    }

    private boolean shouldFlush() {
        if (buffer.size() >= properties.getBatchSize()) {
            return true;
        }

        long elapsedMs = System.currentTimeMillis() - lastFlushAtMs;
        return elapsedMs >= properties.getFlushIntervalMs();
    }

    private boolean tryFlushAndCommit(KafkaConsumer<String, String> kafkaConsumer) {
        try {
            BackupRepository.BatchInsertResult result = repository.insertRows(List.copyOf(buffer));
            buffer.clear();
            kafkaConsumer.commitSync();
            pendingCommit = false;
            lastFlushAtMs = System.currentTimeMillis();

            log.info("Backup service flushed. attemptedRows={}, insertedRows={}",
                    result.attempted(),
                    result.inserted());
            return true;
        } catch (Exception ex) {
            log.warn("Backup service flush failed. bufferedRows={}, error={}", buffer.size(), ex.getMessage(), ex);
            return false;
        }
    }

    private void tryFinalFlush(KafkaConsumer<String, String> kafkaConsumer) {
        if (kafkaConsumer == null || !pendingCommit) {
            return;
        }

        while (pendingCommit) {
            if (tryFlushAndCommit(kafkaConsumer)) {
                return;
            }

            if (!running.get()) {
                return;
            }
            sleep(properties.getFlushRetryBackoffMs());
        }
    }

    private Properties consumerProperties() {
        Properties consumerProperties = new Properties();
        consumerProperties.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        consumerProperties.put(ConsumerConfig.GROUP_ID_CONFIG, properties.getGroupId());
        consumerProperties.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        consumerProperties.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        consumerProperties.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        consumerProperties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, properties.getAutoOffsetReset());
        consumerProperties.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, properties.getMaxPollRecords());
        consumerProperties.put(ConsumerConfig.MAX_POLL_INTERVAL_MS_CONFIG, properties.getMaxPollIntervalMs());
        return consumerProperties;
    }

    private void sleep(long millis) {
        if (millis <= 0) {
            return;
        }

        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
