package com.sahabul.support;

import com.sahabul.entity.Complaint;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.Review;
import com.sahabul.entity.ReviewReply;
import com.sahabul.entity.User;
import com.sahabul.enums.ComplaintReason;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.ComplaintRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.test.context.TestComponent;

/** Testlere, yeni bir oyuncunun yaptığı bekleyen şikâyetleri hazırlar. */
@TestComponent
@RequiredArgsConstructor
public class TestComplaints {

	private final TestUsers testUsers;

	private final ComplaintRepository complaintRepository;

	public Complaint add(Review review) {
		Complaint complaint = newComplaint();
		complaint.setReview(review);
		return complaintRepository.save(complaint);
	}

	public Complaint add(ReviewReply reply) {
		Complaint complaint = newComplaint();
		complaint.setReply(reply);
		return complaintRepository.save(complaint);
	}

	public Complaint add(PlayerAd ad) {
		Complaint complaint = newComplaint();
		complaint.setAd(ad);
		return complaintRepository.save(complaint);
	}

	private Complaint newComplaint() {
		User reporter = testUsers.create(UserRole.PLAYER);
		Complaint complaint = new Complaint();
		complaint.setReporter(reporter);
		complaint.setReporterName(reporter.getFullName());
		complaint.setReason(ComplaintReason.INSULT);
		return complaint;
	}

}
