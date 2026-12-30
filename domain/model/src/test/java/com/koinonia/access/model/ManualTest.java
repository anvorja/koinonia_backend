package com.koinonia.access.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ManualTest {
    private final Manual manual = Manual.load();

    @Test
    void whoHasNoRoleReadsOnlyWhatIsForEveryone() {
        assertThat(titles(Set.of())).contains("Empezar", "Familia y hogar")
                .noneMatch(title -> title.startsWith("Rol: "))
                .doesNotContain("Entrar a la administración", "Atender denuncias");
    }

    @Test
    void theSuperAdministratorReadsAllOfIt() {
        assertThat(manual.chaptersFor(Set.of(Role.SUPER_ADMIN))).isEqualTo(manual.chapters());
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void everyRoleHasItsOwnChapterAndHowToReachItsPages(Role role) {
        assertThat(manual.chapters()).filteredOn(chapter -> chapter.readers().equals(Set.of(role)))
                .anyMatch(chapter -> chapter.title().startsWith("Rol: "));
        assertThat(titles(Set.of(role)).contains("Entrar a la administración")).isEqualTo(role.needsSecondFactor());
    }

    /** If a permission changes, the manual has to change with it. */
    @ParameterizedTest
    @EnumSource(Role.class)
    void explainsTheTasksEachRoleCanDoAndNoOther(Role role) {
        final List<String> titles = titles(Set.of(role));
        assertThat(titles.contains("Verificar personas")).isEqualTo(role.verifiesPeople());
        assertThat(titles.contains("Fichas y acceso")).isEqualTo(role.verifiesPeople());
        assertThat(titles.contains("Responder a las personas")).isEqualTo(role.verifiesPeople());
        assertThat(titles.contains("Publicar la agenda")).isEqualTo(role.editsAgenda());
        assertThat(titles.contains("Actualizar los datos de la iglesia")).isEqualTo(role.editsChurch());
        assertThat(titles.contains("Escribir Primeros Pasos")).isEqualTo(role.writesWelcome());
        assertThat(titles.contains("Aprobar Primeros Pasos")).isEqualTo(role.approvesWelcome());
        assertThat(titles.contains("Dar y quitar roles")).isEqualTo(!role.grants().isEmpty());
        assertThat(titles.contains("Grupos, ministerios y sectores"))
                .isEqualTo(role.grants().stream().anyMatch(Role::isScoped));
        assertThat(titles.contains("Suspender cuentas")).isEqualTo(role.suspendsPeople());
        assertThat(titles.contains("Borrar una cuenta")).isEqualTo(role.closesAccounts());
        assertThat(titles.contains("Organizar visitas")).isEqualTo(role.verifiesPeople());
        assertThat(titles.contains("Hacer una visita"))
                .isEqualTo(role.visitsPeople() || role == Role.SUPER_ADMIN);
        assertThat(titles.contains("Leer las peticiones de oración")).isEqualTo(role.reviewsPrayers());
        assertThat(titles.contains("Aprobar grupos")).isEqualTo(role.approvesGroups());
        assertThat(titles.contains("Ver dónde faltan grupos")).isEqualTo(role.seesCoverage());
        assertThat(titles.contains("Elegir los barrios de un sector")).isEqualTo(role.seesWholeCity());
        assertThat(titles.contains("Ver cuántas personas hay en cada comuna")).isEqualTo(role.seesDistribution());
        assertThat(titles.contains("Pedir voluntarios")).isEqualTo(role.organizesService());
        assertThat(titles.contains("Autorizar tareas delicadas")).isEqualTo(role.clearsVolunteers());
        assertThat(titles.contains("Acompañar a personas nuevas")).isEqualTo(role.welcomesPeople());
        assertThat(titles.contains("Coordinar el acompañamiento en casa"))
                .isEqualTo(role.caresAtHome() || role == Role.SUPER_ADMIN);
        assertThat(titles.contains("Anotar un acompañamiento en casa")).isEqualTo(role.verifiesPeople());
        assertThat(titles.contains("Atender donaciones y préstamos"))
                .isEqualTo(role.attendsNeeds() || role == Role.SUPER_ADMIN);
        assertThat(titles.contains("Mediar en un préstamo"))
                .isEqualTo(role == Role.PASTOR || role == Role.SUPER_ADMIN);
        assertThat(titles.contains("Dirigir tu grupo"))
                .isEqualTo(role == Role.GROUP_LEADER || role == Role.SUPER_ADMIN);
        assertThat(titles.contains("Responder preguntas de la comunidad")).isEqualTo(role.verifiesPeople());
        assertThat(titles.contains("Manejar el asistente")).isEqualTo(role == Role.SUPER_ADMIN);
        assertThat(titles.contains("Atender denuncias")).isEqualTo(role.attendsReports());
    }

    @Test
    void everyTopicHasATitleAndAText() {
        assertThat(manual.chapters()).isNotEmpty().allSatisfy(chapter -> {
            assertThat(chapter.topics()).isNotEmpty();
            assertThat(chapter.topics()).allMatch(topic -> !topic.title().isBlank() && !topic.text().isBlank());
        });
    }

    private List<String> titles(Set<Role> roles) {
        return manual.chaptersFor(roles).stream().map(ManualChapter::title).toList();
    }
}
