package com.propzen.media.internal.persistence;

import com.propzen.media.internal.domain.Photo;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PhotoRepository extends JpaRepository<Photo, Long> {

    List<Photo> findByPropertyIdOrderBySortOrder(long propertyId);

    List<Photo> findByPropertyIdInAndSortOrder(Collection<Long> propertyIds, int sortOrder);

    boolean existsByUploadKey(String uploadKey);

    List<Photo> findByPropertyIdAndStatusOrderBySortOrder(long propertyId, Photo.Status status);

    List<Photo> findByPropertyIdInAndStatusOrderByPropertyIdAscSortOrderAsc(Collection<Long> propertyIds, Photo.Status status);
}
