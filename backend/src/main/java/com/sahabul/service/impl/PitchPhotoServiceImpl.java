package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PitchPhoto;
import com.sahabul.exception.BusinessRuleException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.PitchPhotoRepository;
import com.sahabul.repository.PitchPhotoRepository.PhotoFile;
import com.sahabul.repository.PitchRepository;
import com.sahabul.service.interfaces.IBusinessAccessService;
import com.sahabul.service.interfaces.IPitchPhotoService;
import com.sahabul.util.PhotoEncoder;
import com.sahabul.util.PhotoEncoder.EncodedPhoto;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class PitchPhotoServiceImpl implements IPitchPhotoService {

	private static final int MAX_PHOTOS = 5;

	private final IBusinessAccessService businessAccessService;

	private final PitchRepository pitchRepository;

	private final PitchPhotoRepository pitchPhotoRepository;

	private final TransactionTemplate transactions;

	/** Fotoğrafı işlemek yayında birkaç saniye sürer; bu sırada transaction ve saha kilidi açık tutulmaz. */
	@Override
	public List<Long> add(CurrentUser currentUser, Long pitchId, byte[] file) {
		businessAccessService.requirePitch(currentUser, pitchId);
		EncodedPhoto encoded = encode(file);
		return transactions.execute(transaction -> save(pitchId, encoded));
	}

	@Override
	@Transactional
	public List<Long> remove(CurrentUser currentUser, Long pitchId, Long photoId) {
		int sortOrder = lockSortOrder(currentUser, pitchId, photoId);
		pitchPhotoRepository.deleteOne(photoId);
		pitchPhotoRepository.closeGap(pitchId, sortOrder);
		return pitchPhotoRepository.findIds(pitchId);
	}

	@Override
	@Transactional
	public List<Long> makeCover(CurrentUser currentUser, Long pitchId, Long photoId) {
		int sortOrder = lockSortOrder(currentUser, pitchId, photoId);
		pitchPhotoRepository.moveToFront(pitchId, photoId, sortOrder);
		return pitchPhotoRepository.findIds(pitchId);
	}

	@Override
	@Transactional(readOnly = true)
	public byte[] image(Long photoId) {
		return contentOf(pitchPhotoRepository.findImage(photoId));
	}

	@Override
	@Transactional(readOnly = true)
	public byte[] thumbnail(Long photoId) {
		return contentOf(pitchPhotoRepository.findThumbnail(photoId));
	}

	private EncodedPhoto encode(byte[] file) {
		try {
			return PhotoEncoder.encode(file);
		} catch (IOException exception) {
			throw new BusinessRuleException(ErrorCode.INVALID_PHOTO);
		}
	}

	/** Kilit, aynı anda gelen fotoğrafların 5 sınırını aşmasını önler. */
	private List<Long> save(Long pitchId, EncodedPhoto encoded) {
		Pitch pitch = pitchRepository.lockById(pitchId).orElseThrow();
		int photoCount = pitchPhotoRepository.findIds(pitchId).size();
		if (photoCount >= MAX_PHOTOS) {
			throw new BusinessRuleException(ErrorCode.PHOTO_LIMIT_REACHED);
		}

		PitchPhoto photo = new PitchPhoto();
		photo.setPitch(pitch);
		photo.setSortOrder(photoCount + 1);
		photo.setImage(encoded.image());
		photo.setThumbnail(encoded.thumbnail());
		pitchPhotoRepository.save(photo);
		return pitchPhotoRepository.findIds(pitchId);
	}

	/** Sahayı kilitler, sonra fotoğrafın sırasını okur; sıra işlem bitene kadar değişmez. */
	private int lockSortOrder(CurrentUser currentUser, Long pitchId, Long photoId) {
		businessAccessService.requirePitch(currentUser, pitchId);
		pitchRepository.lockById(pitchId);
		return pitchPhotoRepository.findSortOrder(pitchId, photoId)
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
	}

	private byte[] contentOf(Optional<PhotoFile> file) {
		return file.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND)).getContent();
	}

}
