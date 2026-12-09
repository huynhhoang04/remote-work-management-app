package com.example.remoteapp;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Diễn tập nâng DB V6 có dữ liệu sang schema bảng/kênh mới.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §C1, §F1
 */
@Testcontainers(disabledWithoutDocker = true)
class ProjectChannelMigrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Test
    void upgrade_preservesTasksMessagesAndReadCursor() throws Exception {
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .target("6").load().migrate();
        try (Connection connection = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    insert into users(id,email,password_hash,full_name)
                    values ('00000000-0000-0000-0000-000000000001','migration@example.com','test','Migration');
                    insert into projects(id,name,owner_id) values ('00000000-0000-0000-0000-000000000002','Legacy',
                        '00000000-0000-0000-0000-000000000001');
                    insert into tasks(id,project_id,title,status,priority,created_by)
                    values ('00000000-0000-0000-0000-000000000003','00000000-0000-0000-0000-000000000002','Parent','TODO','MEDIUM',
                        '00000000-0000-0000-0000-000000000001');
                    insert into tasks(id,project_id,parent_task_id,title,status,priority,created_by)
                    values ('00000000-0000-0000-0000-000000000004','00000000-0000-0000-0000-000000000002',
                        '00000000-0000-0000-0000-000000000003','Child','TODO','MEDIUM','00000000-0000-0000-0000-000000000001');
                    insert into conversations(id,project_id,type)
                    values ('00000000-0000-0000-0000-000000000005','00000000-0000-0000-0000-000000000002','GROUP');
                    insert into messages(id,conversation_id,sender_id,content)
                    values ('00000000-0000-0000-0000-000000000006','00000000-0000-0000-0000-000000000005',
                        '00000000-0000-0000-0000-000000000001','History');
                    insert into schedule_events(id,user_id,title,start_time,end_time)
                    values ('00000000-0000-0000-0000-000000000008','00000000-0000-0000-0000-000000000001',
                        'Private legacy event',now(),now()+interval '1 hour');
                    insert into files(id,owner_id,project_id,message_id,name,mime_type,size,storage_key)
                    values ('00000000-0000-0000-0000-000000000009','00000000-0000-0000-0000-000000000001',
                        '00000000-0000-0000-0000-000000000002','00000000-0000-0000-0000-000000000006',
                        'fixture.txt','text/plain',1,'fixture.txt');
                    insert into conversation_members(id,conversation_id,user_id,last_read_message_id)
                    values ('00000000-0000-0000-0000-000000000007','00000000-0000-0000-0000-000000000005',
                        '00000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-000000000006');
                    """);
        }
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()).load().migrate();
        try (Connection connection = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement()) {
            try (ResultSet result = statement.executeQuery("select count(*) total, count(distinct board_id) boards from tasks")) {
                result.next();
                assertThat(result.getInt("total")).isEqualTo(2);
                assertThat(result.getInt("boards")).isEqualTo(1);
            }
            try (ResultSet result = statement.executeQuery("select name,is_default from conversations")) {
                result.next();
                assertThat(result.getString("name")).isEqualTo("chung");
                assertThat(result.getBoolean("is_default")).isTrue();
            }
            try (ResultSet result = statement.executeQuery("select blocks_assignment from schedule_events")) {
                result.next();
                assertThat(result.getBoolean("blocks_assignment")).isFalse();
            }
            try (ResultSet result = statement.executeQuery("select m.content from messages m join conversation_members cm on cm.last_read_message_id=m.id join files f on f.message_id=m.id")) {
                result.next();
                assertThat(result.getString("content")).isEqualTo("History");
            }
        }
    }
}
