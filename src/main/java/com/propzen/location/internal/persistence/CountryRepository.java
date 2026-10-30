package com.propzen.location.internal.persistence;

import com.propzen.location.internal.domain.CountryEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CountryRepository extends JpaRepository<CountryEntity, Long> {

    List<CountryEntity> findAllByOrderByNameAsc();

    Optional<CountryEntity> findByIsoCode(String isoCode);
}
