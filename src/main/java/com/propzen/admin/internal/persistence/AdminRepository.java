package com.propzen.admin.internal.persistence;

import com.propzen.admin.internal.domain.Admin;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AdminRepository extends JpaRepository<Admin, Long> {

    // Written as lower(...) so it uses the unique index on lower(email).
    @Query("select a from Admin a where lower(a.email) = lower(:email)")
    Optional<Admin> findByEmail(@Param("email") String email);

    @Query("select count(a) > 0 from Admin a where lower(a.email) = lower(:email)")
    boolean existsByEmail(@Param("email") String email);

    boolean existsByPhone(String phone);
}
