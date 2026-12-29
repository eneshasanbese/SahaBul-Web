package com.sahabul.repository;

import com.sahabul.entity.District;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface DistrictRepository extends JpaRepository<District, Long> {

	/** Bütün ilçeler, illeriyle birlikte; önce il, sonra ilçe adıyla sıralı. */
	@Query("select d from District d join fetch d.province p order by p.name, d.name")
	List<District> findAllWithProvince();

}
