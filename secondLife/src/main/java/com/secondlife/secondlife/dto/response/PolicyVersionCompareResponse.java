package com.secondlife.secondlife.dto.response;

import java.util.List;

public record PolicyVersionCompareResponse(
        PolicyVersionSummaryResponse fromVersion,
        PolicyVersionSummaryResponse toVersion,
        int addedLines,
        int removedLines,
        int unchangedLines,
        List<DiffLine> diffLines
) {
    public record DiffLine(
            String type,
            Integer oldLineNumber,
            Integer newLineNumber,
            String content
    ) {}
}
