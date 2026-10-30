package com.propzen.location.internal.persistence;

import com.propzen.location.internal.domain.CityEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CityRepository extends JpaRepository<CityEntity, Long> {

    List<CityEntity> findByStatusOrderByNameAsc(String status);

    Optional<CityEntity> findByIdAndStatus(long id, String status);
}
