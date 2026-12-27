package com.koinonia.groups.model.gateways;

import com.koinonia.groups.model.Attendance;
import com.koinonia.groups.model.Meeting;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface MeetingRepository {
    /** Those that a leader changed, from that day on. */
    List<Meeting> findFrom(UUID groupId, LocalDate day);

    void save(Meeting meeting);

    List<Attendance> findAnswers(UUID groupId, LocalDate from);

    /** Only of someone who belongs to the group: leaving it takes their answers away. */
    void saveAnswer(Attendance answer);

    void deleteAnswer(UUID groupId, UUID accountId, LocalDate day);

    /** When that day there is no meeting any more. */
    void deleteAnswers(UUID groupId, LocalDate day);

    /** With the answers of those days. */
    int deleteBefore(LocalDate day);
}
