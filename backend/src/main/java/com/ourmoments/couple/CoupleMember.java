package com.ourmoments.couple;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "couple_members")
@IdClass(CoupleMember.MemberId.class)
public class CoupleMember {

    @Id
    private UUID coupleId;

    @Id
    private UUID userId;

    @Column(nullable = false, length = 30)
    private String nickname;

    private Instant joinedAt;

    protected CoupleMember() {
    }

    public CoupleMember(UUID coupleId, UUID userId, String nickname) {
        this.coupleId = coupleId;
        this.userId = userId;
        this.nickname = nickname;
        this.joinedAt = Instant.now();
    }

    public UUID getCoupleId() {
        return coupleId;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public static class MemberId implements Serializable {
        private UUID coupleId;
        private UUID userId;

        public MemberId() {
        }

        public MemberId(UUID coupleId, UUID userId) {
            this.coupleId = coupleId;
            this.userId = userId;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof MemberId that)) {
                return false;
            }
            return coupleId.equals(that.coupleId) && userId.equals(that.userId);
        }

        @Override
        public int hashCode() {
            return coupleId.hashCode() * 31 + userId.hashCode();
        }
    }
}
