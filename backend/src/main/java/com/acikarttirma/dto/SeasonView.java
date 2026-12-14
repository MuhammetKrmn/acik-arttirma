package com.acikarttirma.dto;

import java.time.Instant;

/** Bir sezon: numarası ve [startsAt, endsAt) aralığı. current: şu anki sezon mu. */
public record SeasonView(int season, Instant startsAt, Instant endsAt, boolean current) {
}
