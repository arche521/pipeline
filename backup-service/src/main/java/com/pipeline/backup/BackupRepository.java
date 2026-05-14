package com.pipeline.backup;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

@Repository
public class BackupRepository {

    private static final List<String> INSERT_COLUMNS = List.of(
            "sessionid",
            "room_name",
            "clientid",
            "tick",
            "timestamp",
            "timestamp_readable",
            "head_x",
            "head_y",
            "head_z",
            "head_rx",
            "head_ry",
            "head_rz",
            "head_rw",
            "hlocal_x",
            "hlocal_y",
            "hlocal_z",
            "hlocal_rx",
            "hlocal_ry",
            "hlocal_rz",
            "hlocal_rw",
            "hips_x",
            "hips_y",
            "hips_z",
            "hips_rx",
            "hips_ry",
            "hips_rz",
            "hips_rw",
            "lclav_x",
            "lclav_y",
            "lclav_z",
            "lclav_rx",
            "lclav_ry",
            "lclav_rz",
            "lclav_rw",
            "rclav_x",
            "rclav_y",
            "rclav_z",
            "rclav_rx",
            "rclav_ry",
            "rclav_rz",
            "rclav_rw",
            "lwrist_x",
            "lwrist_y",
            "lwrist_z",
            "lwrist_rx",
            "lwrist_ry",
            "lwrist_rz",
            "lwrist_rw",
            "rwrist_x",
            "rwrist_y",
            "rwrist_z",
            "rwrist_rx",
            "rwrist_ry",
            "rwrist_rz",
            "rwrist_rw",
            "speech_tick",
            "speech_state");

    private static final List<String> EXTRA_COLUMN_DEFINITIONS = List.of(
            "room_name TEXT",
            "timestamp_readable TIMESTAMP",
            "head_x DOUBLE PRECISION",
            "head_y DOUBLE PRECISION",
            "head_z DOUBLE PRECISION",
            "head_rx DOUBLE PRECISION",
            "head_ry DOUBLE PRECISION",
            "head_rz DOUBLE PRECISION",
            "head_rw DOUBLE PRECISION",
            "hlocal_x DOUBLE PRECISION",
            "hlocal_y DOUBLE PRECISION",
            "hlocal_z DOUBLE PRECISION",
            "hlocal_rx DOUBLE PRECISION",
            "hlocal_ry DOUBLE PRECISION",
            "hlocal_rz DOUBLE PRECISION",
            "hlocal_rw DOUBLE PRECISION",
            "hips_x DOUBLE PRECISION",
            "hips_y DOUBLE PRECISION",
            "hips_z DOUBLE PRECISION",
            "hips_rx DOUBLE PRECISION",
            "hips_ry DOUBLE PRECISION",
            "hips_rz DOUBLE PRECISION",
            "hips_rw DOUBLE PRECISION",
            "lclav_x DOUBLE PRECISION",
            "lclav_y DOUBLE PRECISION",
            "lclav_z DOUBLE PRECISION",
            "lclav_rx DOUBLE PRECISION",
            "lclav_ry DOUBLE PRECISION",
            "lclav_rz DOUBLE PRECISION",
            "lclav_rw DOUBLE PRECISION",
            "rclav_x DOUBLE PRECISION",
            "rclav_y DOUBLE PRECISION",
            "rclav_z DOUBLE PRECISION",
            "rclav_rx DOUBLE PRECISION",
            "rclav_ry DOUBLE PRECISION",
            "rclav_rz DOUBLE PRECISION",
            "rclav_rw DOUBLE PRECISION",
            "lwrist_x DOUBLE PRECISION",
            "lwrist_y DOUBLE PRECISION",
            "lwrist_z DOUBLE PRECISION",
            "lwrist_rx DOUBLE PRECISION",
            "lwrist_ry DOUBLE PRECISION",
            "lwrist_rz DOUBLE PRECISION",
            "lwrist_rw DOUBLE PRECISION",
            "rwrist_x DOUBLE PRECISION",
            "rwrist_y DOUBLE PRECISION",
            "rwrist_z DOUBLE PRECISION",
            "rwrist_rx DOUBLE PRECISION",
            "rwrist_ry DOUBLE PRECISION",
            "rwrist_rz DOUBLE PRECISION",
            "rwrist_rw DOUBLE PRECISION",
            "speech_tick BIGINT",
            "speech_state BOOLEAN");

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final String tableName;
    private final String insertSql;

    public BackupRepository(
            JdbcTemplate jdbcTemplate,
            TransactionTemplate transactionTemplate,
            BackupProperties properties) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = transactionTemplate;
        this.tableName = properties.getTableName();
        this.insertSql = buildInsertSql(tableName);
    }

    public void ensureTable() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS %s (
                    sessionid BIGINT NOT NULL,
                    room_name TEXT,
                    clientid BIGINT NOT NULL,
                    tick BIGINT NOT NULL,
                    timestamp BIGINT NOT NULL,
                    timestamp_readable TIMESTAMP,

                    head_x DOUBLE PRECISION,
                    head_y DOUBLE PRECISION,
                    head_z DOUBLE PRECISION,
                    head_rx DOUBLE PRECISION,
                    head_ry DOUBLE PRECISION,
                    head_rz DOUBLE PRECISION,
                    head_rw DOUBLE PRECISION,

                    hlocal_x DOUBLE PRECISION,
                    hlocal_y DOUBLE PRECISION,
                    hlocal_z DOUBLE PRECISION,
                    hlocal_rx DOUBLE PRECISION,
                    hlocal_ry DOUBLE PRECISION,
                    hlocal_rz DOUBLE PRECISION,
                    hlocal_rw DOUBLE PRECISION,

                    hips_x DOUBLE PRECISION,
                    hips_y DOUBLE PRECISION,
                    hips_z DOUBLE PRECISION,
                    hips_rx DOUBLE PRECISION,
                    hips_ry DOUBLE PRECISION,
                    hips_rz DOUBLE PRECISION,
                    hips_rw DOUBLE PRECISION,

                    lclav_x DOUBLE PRECISION,
                    lclav_y DOUBLE PRECISION,
                    lclav_z DOUBLE PRECISION,
                    lclav_rx DOUBLE PRECISION,
                    lclav_ry DOUBLE PRECISION,
                    lclav_rz DOUBLE PRECISION,
                    lclav_rw DOUBLE PRECISION,

                    rclav_x DOUBLE PRECISION,
                    rclav_y DOUBLE PRECISION,
                    rclav_z DOUBLE PRECISION,
                    rclav_rx DOUBLE PRECISION,
                    rclav_ry DOUBLE PRECISION,
                    rclav_rz DOUBLE PRECISION,
                    rclav_rw DOUBLE PRECISION,

                    lwrist_x DOUBLE PRECISION,
                    lwrist_y DOUBLE PRECISION,
                    lwrist_z DOUBLE PRECISION,
                    lwrist_rx DOUBLE PRECISION,
                    lwrist_ry DOUBLE PRECISION,
                    lwrist_rz DOUBLE PRECISION,
                    lwrist_rw DOUBLE PRECISION,

                    rwrist_x DOUBLE PRECISION,
                    rwrist_y DOUBLE PRECISION,
                    rwrist_z DOUBLE PRECISION,
                    rwrist_rx DOUBLE PRECISION,
                    rwrist_ry DOUBLE PRECISION,
                    rwrist_rz DOUBLE PRECISION,
                    rwrist_rw DOUBLE PRECISION,

                    speech_tick BIGINT,
                    speech_state BOOLEAN,
                    PRIMARY KEY (sessionid, clientid, tick)
                )
                """.formatted(tableName));

        for (String columnDefinition : EXTRA_COLUMN_DEFINITIONS) {
            jdbcTemplate.execute("""
                    ALTER TABLE %s
                    ADD COLUMN IF NOT EXISTS %s
                    """.formatted(tableName, columnDefinition));
        }
    }

    public BatchInsertResult insertRows(List<BackupRow> rows) {
        if (rows.isEmpty()) {
            return new BatchInsertResult(0, 0);
        }

        Integer inserted = transactionTemplate.execute(status -> {
            int[][] counts = jdbcTemplate.batchUpdate(
                    insertSql,
                    rows,
                    rows.size(),
                    this::bindRow);

            return Arrays.stream(counts)
                    .flatMapToInt(Arrays::stream)
                    .map(count -> count == Statement.SUCCESS_NO_INFO ? 1 : Math.max(count, 0))
                    .sum();
        });

        return new BatchInsertResult(rows.size(), inserted == null ? 0 : inserted);
    }

    public String tableName() {
        return tableName;
    }

    private static String buildInsertSql(String tableName) {
        List<String> placeholders = new ArrayList<>(Collections.nCopies(INSERT_COLUMNS.size(), "?"));

        return """
                INSERT INTO %s (
                    %s
                ) VALUES (
                    %s
                )
                ON CONFLICT (sessionid, clientid, tick) DO NOTHING
                """.formatted(
                tableName,
                String.join(",\n                    ", INSERT_COLUMNS),
                String.join(", ", placeholders));
    }

    private void bindRow(PreparedStatement ps, BackupRow row) throws SQLException {
        int index = 1;
        ps.setLong(index++, row.sessionId());
        ps.setString(index++, row.roomName());
        ps.setLong(index++, row.clientId());
        ps.setLong(index++, row.tick());
        ps.setLong(index++, row.timestamp());
        ps.setObject(index++, row.timestampReadable());
        index = bindJoint(ps, index, row.head());
        index = bindJoint(ps, index, row.hlocal());
        index = bindJoint(ps, index, row.hips());
        index = bindJoint(ps, index, row.lclav());
        index = bindJoint(ps, index, row.rclav());
        index = bindJoint(ps, index, row.lwrist());
        index = bindJoint(ps, index, row.rwrist());
        ps.setObject(index++, row.speechTick());
        ps.setObject(index, row.speechState());
    }

    private int bindJoint(PreparedStatement ps, int index, BackupRow.JointValue joint) throws SQLException {
        ps.setObject(index++, joint.x());
        ps.setObject(index++, joint.y());
        ps.setObject(index++, joint.z());
        ps.setObject(index++, joint.rx());
        ps.setObject(index++, joint.ry());
        ps.setObject(index++, joint.rz());
        ps.setObject(index++, joint.rw());
        return index;
    }

    public record BatchInsertResult(int attempted, int inserted) {
    }
}
