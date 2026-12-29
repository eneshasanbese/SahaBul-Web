package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import java.util.List;

/** Saha fotoğrafları (FR-15). Listeler, sahanın fotoğraf kimliklerinin yeni sırasıdır; ilki kapaktır. */
public interface IPitchPhotoService {

	List<Long> add(CurrentUser currentUser, Long pitchId, byte[] file);

	List<Long> remove(CurrentUser currentUser, Long pitchId, Long photoId);

	List<Long> makeCover(CurrentUser currentUser, Long pitchId, Long photoId);

	byte[] image(Long photoId);

	byte[] thumbnail(Long photoId);

}
