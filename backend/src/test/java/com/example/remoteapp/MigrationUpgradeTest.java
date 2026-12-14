package com.example.remoteapp;

import static org.assertj.core.api.Assertions.*;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;

/** Diễn tập nâng DB V6 có dữ liệu sang V18, chạy lặp không sửa/xóa dữ liệu cũ.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §I */
@Testcontainers(disabledWithoutDocker=true)
class MigrationUpgradeTest {
    @Container static final PostgreSQLContainer<?> DB=new PostgreSQLContainer<>("postgres:16-alpine");
    @Test void upgradesLegacyDataAndValidatesChecksumsAcrossRestart() {
        Flyway.configure().dataSource(DB.getJdbcUrl(),DB.getUsername(),DB.getPassword()).target("6").load().migrate();
        JdbcTemplate db=new JdbcTemplate(new DriverManagerDataSource(DB.getJdbcUrl(),DB.getUsername(),DB.getPassword()));
        UUID user=UUID.randomUUID(),peer=UUID.randomUUID(),project=UUID.randomUUID(),deletedProject=UUID.randomUUID(),task=UUID.randomUUID(),subtask=UUID.randomUUID(),deletedTask=UUID.randomUUID();
        UUID channel=UUID.randomUUID(),direct=UUID.randomUUID(),message=UUID.randomUUID(),file=UUID.randomUUID(),avatar=UUID.randomUUID(),event=UUID.randomUUID(),invite=UUID.randomUUID();
        db.update("insert into users(id,email,password_hash,full_name) values (?,?,?,?)",user,"legacy@example.invalid","fake-hash","Legacy");
        db.update("insert into users(id,email,password_hash,full_name) values (?,?,?,?)",peer,"peer@example.invalid","fake-hash","Peer");
        db.update("insert into projects(id,name,owner_id) values (?,?,?)",project,"Legacy project",user);
        db.update("insert into projects(id,name,owner_id,deleted_at) values (?,?,?,now())",deletedProject,"Deleted project",user);
        db.update("insert into project_members(id,project_id,user_id,role) values (?,?,?,'OWNER')",UUID.randomUUID(),project,user);
        db.update("insert into tasks(id,project_id,title,status,priority,created_by) values (?,?,?,'TODO','MEDIUM',?)",task,project,"Legacy task",user);
        db.update("insert into tasks(id,project_id,parent_task_id,title,status,priority,created_by) values (?,?,?,?,'DOING','LOW',?)",subtask,project,task,"Legacy child",user);
        db.update("insert into tasks(id,project_id,title,status,priority,created_by,deleted_at) values (?,?,?,'DONE','HIGH',?,now())",deletedTask,deletedProject,"Old deleted task",user);
        db.update("insert into task_assignees(id,task_id,user_id) values (?,?,?)",UUID.randomUUID(),task,user);
        db.update("insert into conversations(id,project_id,type) values (?,?,'GROUP')",channel,project);
        String key=user.toString().compareTo(peer.toString())<0?user+"_"+peer:peer+"_"+user;
        db.update("insert into conversations(id,type,direct_key) values (?,'DIRECT',?)",direct,key);
        db.update("insert into messages(id,conversation_id,sender_id,content,client_message_id) values (?,?,?,?,?)",message,channel,user,"Legacy message",UUID.randomUUID());
        db.update("insert into conversation_members(id,conversation_id,user_id,last_read_message_id) values (?,?,?,?)",UUID.randomUUID(),channel,user,message);
        db.update("insert into files(id,owner_id,message_id,name,mime_type,size,storage_key) values (?,?,?,?,'text/plain',1,?)",file,user,message,"legacy.txt","legacy-key");
        db.update("insert into files(id,owner_id,name,mime_type,size,storage_key) values (?,?,?,'image/png',1,?)",avatar,user,"avatar.png","legacy-avatar");
        db.update("update users set avatar_url=? where id=?","/api/v1/files/"+avatar,user);
        db.update("insert into schedule_events(id,user_id,title,start_time,end_time) values (?,?,?,'2026-12-10T04:00:00Z','2026-12-10T05:00:00Z')",event,user,"Legacy schedule");
        db.update("insert into project_invites(id,project_id,created_by,code) values (?,?,?,'ABCD1234EFGH')",invite,project,user);
        var latest=Flyway.configure().dataSource(DB.getJdbcUrl(),DB.getUsername(),DB.getPassword()).load();
        assertThat(latest.migrate().migrationsExecuted).isEqualTo(12);
        latest.validate();
        assertThat(db.queryForObject("select avatar_key from users where id=?",String.class,user)).startsWith("user-");
        assertThat(db.queryForObject("select cover_key from users where id=?",String.class,user)).startsWith("profile-");
        assertThat(db.queryForObject("select avatar_key from projects where id=?",String.class,project)).startsWith("project-");
        assertThat(db.queryForObject("select cover_key from projects where id=?",String.class,project)).startsWith("cover-");
        assertThat(db.queryForObject("select avatar_url from projects where id=?",String.class,project)).isNull();
        assertThat(db.queryForObject("select cover_url from projects where id=?",String.class,project)).isNull();
        assertThat(db.queryForObject("select mentions from messages where id=?",String.class,message)).isNull();
        assertThat(db.queryForObject("select ai from messages where id=?",String.class,message)).isNull();
        assertThat(db.queryForObject("select ai_job_id from messages where id=?",UUID.class,message)).isNull();
        assertThat(db.queryForObject("select ai_prompt from projects where id=?",String.class,project)).isNull();
        assertThat(db.queryForObject("select count(*) from ai_chat_jobs",Integer.class)).isZero();
        assertThat(db.queryForObject("select name from conversations where id=?",String.class,channel)).isEqualTo("chung");
        assertThat(db.queryForObject("select is_default from conversations where id=?",Boolean.class,channel)).isTrue();
        assertThat(db.queryForObject("select direct_key from conversations where id=?",String.class,direct)).isEqualTo(key);
        UUID board=db.queryForObject("select id from task_boards where project_id=? and is_default",UUID.class,project);
        assertThat(db.queryForList("select board_id from tasks where project_id=?",UUID.class,project)).containsOnly(board).hasSize(2);
        assertThat(db.queryForObject("select count(*) from task_boards where project_id=?",Integer.class,deletedProject)).isEqualTo(1);
        assertThat(db.queryForObject("select count(*) from tasks",Integer.class)).isEqualTo(3);
        assertThat(db.queryForObject("select count(*) from task_assignees where task_id=?",Integer.class,task)).isEqualTo(1);
        assertThat(db.queryForObject("select kind from messages where id=?",String.class,message)).isEqualTo("USER");
        assertThat(db.queryForObject("select content from messages where id=?",String.class,message)).isEqualTo("Legacy message");
        assertThat(db.queryForObject("select last_read_message_id from conversation_members where conversation_id=?",UUID.class,channel)).isEqualTo(message);
        assertThat(db.queryForObject("select muted from conversation_members where conversation_id=?",Boolean.class,channel)).isFalse();
        assertThat(db.queryForObject("select conversation_id from files where id=?",UUID.class,file)).isEqualTo(channel);
        assertThat(db.queryForObject("select public_avatar from files where id=?",Boolean.class,avatar)).isTrue();
        assertThat(db.queryForObject("select blocks_assignment from schedule_events where id=?",Boolean.class,event)).isFalse();
        assertThat(db.queryForObject("select code from project_invites where id=?",String.class,invite)).isEqualTo("ABCD1234EFGH");
        assertThat(db.queryForObject("select target_email from project_invites where id=?",String.class,invite)).isNull();
        assertThat(db.queryForObject("select count(*) from notification_preferences",Integer.class)).isZero();
        assertThat(latest.migrate().migrationsExecuted).isZero();latest.validate();
    }
}
