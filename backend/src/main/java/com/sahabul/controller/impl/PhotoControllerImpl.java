package com.sahabul.controller.impl;

import com.sahabul.controller.interfaces.IPhotoController;
import com.sahabul.service.interfaces.IPitchPhotoService;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PhotoControllerImpl implements IPhotoController {

	/** Bir adresteki fotoğraf hiç değişmez; yeni fotoğraf yeni adres alır. Telefon dosyayı bir yıl saklar. */
	private static final CacheControl ONE_YEAR = CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable();

	private final IPitchPhotoService pitchPhotoService;

	@Override
	public ResponseEntity<byte[]> image(Long id) {
		return toResponse(pitchPhotoService.image(id));
	}

	@Override
	public ResponseEntity<byte[]> thumbnail(Long id) {
		return toResponse(pitchPhotoService.thumbnail(id));
	}

	private ResponseEntity<byte[]> toResponse(byte[] photo) {
		return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(ONE_YEAR).body(photo);
	}

}
