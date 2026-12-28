package com.ridealert.auth.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Modifying
    @Query("""
            UPDATE RefreshToken rt
               SET rt.revokedAt = :now
             WHERE rt.subjectType = :subjectType
               AND rt.subjectId = :subjectId
               AND rt.revokedAt IS NULL
            """)
    int revokeAllForSubject(
            @Param("subjectType") RefreshToken.SubjectType subjectType,
            @Param("subjectId") UUID subjectId,
            @Param("now") Instant now
    );
}
