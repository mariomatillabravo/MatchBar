package com.matchbar.dto.response;

import com.matchbar.entity.Bar;
import java.math.BigDecimal;
import java.util.List;

public record PendingBarResponse(
        String id,
        String name,
        String description,
        String address,
        BigDecimal latitude,
        BigDecimal longitude,
        Bar.LocationStatus locationStatus,
        String ownerName,
        String ownerEmail,
        String ownerPhone,
        String licenseDocFilename,
        String licenseDocUrl,
        List<String> photoUrls,
        List<String> menuUrls) {}
