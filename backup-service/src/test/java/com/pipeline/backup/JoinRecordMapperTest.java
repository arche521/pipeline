package com.pipeline.backup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class JoinRecordMapperTest {

    private final JoinRecordMapper mapper = new JoinRecordMapper(new ObjectMapper(), new BackupProperties());

    @Test
    void mapsJoinPayloadToBackupRow() throws Exception {
        String payload = """
                {
                  "sessionId": 10,
                  "clientId": 20,
                  "timestamp": 123456789,
                  "tick": 30,
                  "pose": {"joints": []},
                  "speech": {"matched": true, "tick": 30}
                }
                """;

        BackupRow row = mapper.toRow(payload);

        assertThat(row.sessionId()).isEqualTo(10);
        assertThat(row.clientId()).isEqualTo(20);
        assertThat(row.tick()).isEqualTo(30);
        assertThat(row.timestamp()).isEqualTo(123456789);
        assertThat(row.timestampReadable()).isEqualTo(
                LocalDateTime.of(1970, 1, 2, 19, 17, 36, 789000000));
    }

    @Test
    void rejectsPayloadWithoutPrimaryKeyFields() {
        assertThatThrownBy(() -> mapper.toRow("{\"sessionId\":1,\"clientId\":2,\"timestamp\":3}"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("tick");
    }
}
