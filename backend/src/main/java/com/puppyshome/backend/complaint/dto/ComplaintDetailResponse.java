package com.puppyshome.backend.complaint.dto;

import java.util.List;

public record ComplaintDetailResponse(
        ComplaintResponse complaint,
        List<ComplaintEvidenceResponse> evidence,
        List<ComplaintMessageResponse> messages) {
}
