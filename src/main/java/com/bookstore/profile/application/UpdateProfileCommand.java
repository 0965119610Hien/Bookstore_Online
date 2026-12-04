package com.bookstore.profile.application;

import java.time.LocalDate;

public record UpdateProfileCommand(String fullName, String phone, LocalDate birthday, String avatarUrl) {
}
