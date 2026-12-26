package com.koinonia.people.persistence;

import com.koinonia.people.model.Baptism;
import com.koinonia.people.model.Membership;
import com.koinonia.people.model.RecordFacts;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The facts of a person have the same columns in every table that keeps them. */
final class FactColumns {
    static final String NAMES = "legal_name, birth_date, membership, attending_since, member_since, baptism, "
            + "baptized_on, email, neighborhood, occupation, campus, address";
    static final String VALUES = ":legalName, :birthDate, :membership, :attendingSince, :memberSince, :baptism, "
            + ":baptizedOn, :email, :neighborhood, :occupation, :campus, :address";

    private FactColumns() {
    }

    static JdbcClient.StatementSpec bind(JdbcClient.StatementSpec statement, RecordFacts facts) {
        return statement.param("legalName", facts.legalName())
                .param("birthDate", facts.birthDate(), Types.DATE)
                .param("membership", facts.membership().name())
                .param("attendingSince", facts.attendingSince(), Types.DATE)
                .param("memberSince", facts.memberSince(), Types.DATE)
                .param("baptism", facts.baptism().name())
                .param("baptizedOn", facts.baptizedOn(), Types.DATE)
                .param("email", facts.email(), Types.VARCHAR)
                .param("neighborhood", facts.neighborhood(), Types.VARCHAR)
                .param("occupation", facts.occupation(), Types.VARCHAR)
                .param("campus", facts.campus(), Types.VARCHAR)
                .param("address", facts.address(), Types.VARCHAR);
    }

    static RecordFacts read(ResultSet row) throws SQLException {
        return new RecordFacts(row.getString("legal_name"), row.getObject("birth_date", LocalDate.class),
                Membership.valueOf(row.getString("membership")), row.getObject("attending_since", LocalDate.class),
                row.getObject("member_since", LocalDate.class), Baptism.valueOf(row.getString("baptism")),
                row.getObject("baptized_on", LocalDate.class), row.getString("email"),
                row.getString("neighborhood"), row.getString("occupation"), row.getString("campus"),
                row.getString("address"));
    }
}
