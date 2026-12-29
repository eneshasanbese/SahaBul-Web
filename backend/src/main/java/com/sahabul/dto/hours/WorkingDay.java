package com.sahabul.dto.hours;

/** Haftanın bir gününün saatleri; 1 pazartesidir. Kapalı günde iki saat de null'dır. */
public record WorkingDay(int dayOfWeek, Integer openHour, Integer closeHour) {
}
