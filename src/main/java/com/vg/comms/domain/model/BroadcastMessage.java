package com.vg.comms.domain.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Table("broadcast_messages")
public class BroadcastMessage {

    @Id
    private UUID id;

    @Column("sender_user_id")
    private UUID senderUserId;

    @Column("sender_role")
    private String senderRole;

    @Column("segment_type")
    private String segmentType;

    @Column("grade_id")
    private Integer gradeId;

    @Column("section_id")
    private Integer sectionId;

    @Column("plantilla_id")
    private String plantillaId;

    @Column("recipient_count")
    private Integer recipientCount;

    @Column("status")
    private String status;

    @Column("sent_at")
    private LocalDateTime sentAt;

    public BroadcastMessage() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getSenderUserId() { return senderUserId; }
    public void setSenderUserId(UUID senderUserId) { this.senderUserId = senderUserId; }
    public String getSenderRole() { return senderRole; }
    public void setSenderRole(String senderRole) { this.senderRole = senderRole; }
    public String getSegmentType() { return segmentType; }
    public void setSegmentType(String segmentType) { this.segmentType = segmentType; }
    public Integer getGradeId() { return gradeId; }
    public void setGradeId(Integer gradeId) { this.gradeId = gradeId; }
    public Integer getSectionId() { return sectionId; }
    public void setSectionId(Integer sectionId) { this.sectionId = sectionId; }
    public String getPlantillaId() { return plantillaId; }
    public void setPlantillaId(String plantillaId) { this.plantillaId = plantillaId; }
    public Integer getRecipientCount() { return recipientCount; }
    public void setRecipientCount(Integer recipientCount) { this.recipientCount = recipientCount; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDateTime getSentAt() { return sentAt; }
    public void setSentAt(LocalDateTime sentAt) { this.sentAt = sentAt; }
}
