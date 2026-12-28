package com.matchbar.dto.request;

import jakarta.validation.constraints.*;

public record BarAdminUpdateRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 2000) String description,
        @NotBlank @Size(max = 200) String address,
        @Size(max = 20) String ownerPhone) {}
