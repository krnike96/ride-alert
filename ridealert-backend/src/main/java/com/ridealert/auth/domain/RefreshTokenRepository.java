package com.ridealert.auth.domain;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT rt FROM RefreshToken rt WHERE rt.tokenHash = :tokenHash")
    Optional<RefreshToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    @Query("""
            SELECT rt
              FROM RefreshToken rt
             WHERE rt.subjectType = :subjectType
               AND rt.subjectId = :subjectId
               AND rt.revokedAt IS NULL
               AND rt.expiresAt > :now
            """)
    List<RefreshToken> findActiveForSubject(
            @Param("subjectType") RefreshToken.SubjectType subjectType,
            @Param("subjectId") UUID subjectId,
            @Param("now") Instant now
    );

    @Query("""
            SELECT COUNT(rt) > 0
              FROM RefreshToken rt
             WHERE rt.subjectType = :subjectType
               AND rt.subjectId = :subjectId
               AND rt.revokedAt IS NULL
               AND rt.expiresAt > :now
            """)
    boolean existsActiveForSubject(
            @Param("subjectType") RefreshToken.SubjectType subjectType,
            @Param("subjectId") UUID subjectId,
            @Param("now") Instant now
    );

    @Query("""
            SELECT COUNT(rt) > 0
              FROM RefreshToken rt
             WHERE rt.subjectType = :subjectType
               AND rt.subjectId = :subjectId
               AND rt.deviceId = :deviceId
               AND rt.revokedAt IS NULL
               AND rt.expiresAt > :now
            """)
    boolean existsActiveForSubjectAndDevice(
            @Param("subjectType") RefreshToken.SubjectType subjectType,
            @Param("subjectId") UUID subjectId,
            @Param("deviceId") UUID deviceId,
            @Param("now") Instant now
    );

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

    @Modifying
    @Query("""
            DELETE FROM RefreshToken rt
             WHERE rt.expiresAt < :cutoff
                OR (rt.revokedAt IS NOT NULL AND rt.revokedAt < :cutoff)
            """)
    int deleteExpiredOrRevokedBefore(@Param("cutoff") Instant cutoff);
}
