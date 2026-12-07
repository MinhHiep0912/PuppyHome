package com.puppyshome.backend.news.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record NewsCreateRequest(
        @NotBlank
        @Size(max = 255)
        String title,

        @Size(max = 255)
        @Pattern(regexp = "[a-z0-9-]*")
        String slug,

        @NotBlank
        @Pattern(regexp = "QUEST|EVENT|LOCATION")
        String category,

        @Size(max = 500)
        String summary,

        @NotBlank
        String content,

        @Size(max = 2048)
        String coverImageUrl,

        @Size(max = 2048)
        String externalLink,

        @Pattern(regexp = "PUBLISHED|UNPUBLISHED")
        String status
) {
}
