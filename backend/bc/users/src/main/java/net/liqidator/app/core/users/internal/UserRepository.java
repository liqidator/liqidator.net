package net.liqidator.app.core.users.internal;

import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class UserRepository {
    private final JdbcClient jdbc;

    // The pool of the users database role (TECHNOLOGY-014).
    UserRepository(@Qualifier("usersDataSource") DataSource dataSource) {
        this.jdbc = JdbcClient.create(dataSource);
    }

    /** Stores the user unless the registration already has one; returns the id that is stored. */
    UUID insertOrFind(UUID registrationId, User user) {
        // DO NOTHING would return no row on conflict; the no-op update returns the existing id atomically.
        return jdbc.sql("""
                INSERT INTO users.app_user (id, registration_id, email, first_name, last_name)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (registration_id) DO UPDATE SET registration_id = excluded.registration_id
                RETURNING id
                """)
                .params(user.id(), registrationId, user.email(), user.firstName(), user.lastName())
                .query(UUID.class)
                .single();
    }
}
