package com.koinonia.groups.persistence;

import com.koinonia.groups.model.Attendance;
import com.koinonia.groups.model.Meeting;
import com.koinonia.groups.model.gateways.MeetingRepository;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcMeetingRepository implements MeetingRepository {
    private static final String GROUP = "group";
    private static final String ACCOUNT = "account";
    private static final String DAY = "day";

    private final JdbcClient jdbc;

    JdbcMeetingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Meeting> findFrom(UUID groupId, LocalDate day) {
        return jdbc.sql("SELECT * FROM groups.meeting WHERE group_id = :group AND day >= :day ORDER BY day")
                .param(GROUP, groupId).param(DAY, day)
                .query((row, index) -> new Meeting(groupId, row.getObject(DAY, LocalDate.class),
                        row.getObject("starts_at", LocalTime.class), row.getString("topic"), row.getBoolean("extra"),
                        row.getBoolean("cancelled"))).list();
    }

    @Override
    public void save(Meeting meeting) {
        jdbc.sql("""
                        INSERT INTO groups.meeting (group_id, day, starts_at, topic, extra, cancelled)
                        VALUES (:group, :day, :time, :topic, :extra, :cancelled)
                        ON CONFLICT (group_id, day) DO UPDATE
                        SET starts_at = excluded.starts_at, topic = excluded.topic, extra = excluded.extra,
                            cancelled = excluded.cancelled
                        """)
                .param(GROUP, meeting.groupId()).param(DAY, meeting.day()).param("time", meeting.time(), Types.TIME)
                .param("topic", meeting.topic(), Types.VARCHAR).param("extra", meeting.extra())
                .param("cancelled", meeting.cancelled()).update();
    }

    @Override
    public List<Attendance> findAnswers(UUID groupId, LocalDate from) {
        return jdbc.sql("SELECT * FROM groups.attendance WHERE group_id = :group AND day >= :day")
                .param(GROUP, groupId).param(DAY, from)
                .query((row, index) -> new Attendance(groupId, row.getObject("account_id", UUID.class),
                        row.getObject(DAY, LocalDate.class), row.getBoolean("going"))).list();
    }

    @Override
    public void saveAnswer(Attendance answer) {
        // They may leave at this very moment: then there is nothing to save.
        jdbc.sql("""
                        INSERT INTO groups.attendance (group_id, account_id, day, going)
                        SELECT group_id, account_id, :day, :going FROM groups.membership
                        WHERE group_id = :group AND account_id = :account AND status = 'IN' FOR KEY SHARE
                        ON CONFLICT (group_id, account_id, day) DO UPDATE SET going = excluded.going
                        """)
                .param(GROUP, answer.groupId()).param(ACCOUNT, answer.accountId()).param(DAY, answer.day())
                .param("going", answer.going()).update();
    }

    @Override
    public void deleteAnswer(UUID groupId, UUID accountId, LocalDate day) {
        jdbc.sql("DELETE FROM groups.attendance WHERE group_id = :group AND account_id = :account AND day = :day")
                .param(GROUP, groupId).param(ACCOUNT, accountId).param(DAY, day).update();
    }

    @Override
    public void deleteAnswers(UUID groupId, LocalDate day) {
        jdbc.sql("DELETE FROM groups.attendance WHERE group_id = :group AND day = :day").param(GROUP, groupId)
                .param(DAY, day).update();
    }

    @Override
    public int deleteBefore(LocalDate day) {
        return jdbc.sql("DELETE FROM groups.attendance WHERE day < :day").param(DAY, day).update()
                + jdbc.sql("DELETE FROM groups.meeting WHERE day < :day").param(DAY, day).update();
    }
}
