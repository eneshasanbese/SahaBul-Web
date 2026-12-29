package com.sahabul.controller.interfaces;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** Saha fotoğraflarının dosyaları; giriş yapmadan açılır. */
public interface IPhotoController {

	@GetMapping("/api/photos/{id}")
	ResponseEntity<byte[]> image(@PathVariable Long id);

	@GetMapping("/api/photos/{id}/thumbnail")
	ResponseEntity<byte[]> thumbnail(@PathVariable Long id);

}
