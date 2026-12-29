package com.sahabul.dto.account;

import com.sahabul.validation.ValidPhone;

public record ChangePhoneRequest(@ValidPhone String phone) {
}
