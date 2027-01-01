package com.koinonia.notices;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class NoticeKindTest {
    @Test
    void whatKeepsPeopleSafeCannotBeSilenced() {
        assertThat(Arrays.stream(NoticeKind.values()).filter(each -> each.topic().isEmpty()))
                .containsExactlyInAnyOrder(NoticeKind.ACCOUNT_VERIFIED, NoticeKind.ACCOUNT_ANSWERED,
                        NoticeKind.AUTHENTICATOR_REMOVED, NoticeKind.ERASURE_WAITING,
                        NoticeKind.BACKUP_MADE, NoticeKind.BACKUP_DEVICE_ADDED,
                        NoticeKind.BACKUP_REFUSED,
                        NoticeKind.DATA_CHANGED, NoticeKind.DATA_ANSWERED,
                        NoticeKind.URGENT_REPORT, NoticeKind.VISIT_ASSIGNED, NoticeKind.EVENT_CHANGED,
                        NoticeKind.TRIP_CHANGED, NoticeKind.CARE_VISIT, NoticeKind.CARE_CHANGED,
                        NoticeKind.CARE_INCIDENT, NoticeKind.EMERGENCY, NoticeKind.EMERGENCY_HELP,
                        NoticeKind.EMERGENCY_TASK, NoticeKind.EMERGENCY_CHANGED,
                        NoticeKind.WORKSHOP_CHANGED, NoticeKind.ASSISTANT_ANSWERED);
    }

    @Test
    void everyTopicSilencesSomethingAndSaysWhat() {
        assertThat(Arrays.stream(NoticeKind.values()).map(NoticeKind::topic).flatMap(Optional::stream)
                .collect(Collectors.toSet())).containsExactlyInAnyOrder(NoticeTopic.values());
        assertThat(NoticeTopic.values()).allSatisfy(each -> {
            assertThat(each.title()).isNotBlank();
            assertThat(each.text()).endsWith(".");
        });
    }

    @Test
    void onlyTheTasksOfTheOfficeAreForItsRoles() {
        assertThat(NoticeTopic.values()).filteredOn(NoticeTopic::isForOffice).containsExactly(NoticeTopic.OFFICE);
    }
}
