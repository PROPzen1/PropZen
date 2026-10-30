package com.propzen.location.internal.persistence;

import com.propzen.location.internal.domain.LocalityEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LocalityRepository extends JpaRepository<LocalityEntity, Long> {

    Optional<LocalityEntity> findByIdAndStatus(long id, String status);

    @Query("select l.id from LocalityEntity l where l.cityId = :cityId")
    List<Long> findIdsByCityId(@Param("cityId") long cityId);

    /**
     * Typo-tolerant suggestions using pg_trgm. A locality matches if its name or another spelling contains the text,
     * or is similar enough to it (word similarity, which compares the text with the best-matching part).
     * Order: names starting with the text, then the most similar (to any part, then to the whole name), then by name.
     */
    @Query(nativeQuery = true, value = """
            select l.* from localities l
             where l.city_id = :cityId
               and l.status = 'active'
               and (locality_search_text(l.name, l.other_spellings) like '%' || :text || '%'
                    or word_similarity(:text, locality_search_text(l.name, l.other_spellings)) >= :minSimilarity)
             order by (lower(l.name) like :text || '%') desc,
                      word_similarity(:text, locality_search_text(l.name, l.other_spellings)) desc,
                      similarity(:text, lower(l.name)) desc,
                      l.name
             limit :limit""")
    List<LocalityEntity> suggest(@Param("cityId") long cityId, @Param("text") String lowerCaseText,
                                 @Param("minSimilarity") double minSimilarity, @Param("limit") int limit);
}
