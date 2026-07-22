package com.koa.payments.payment.repository;

import java.util.List;

import com.koa.payments.payment.entity.PaymentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<PaymentEntity, Long> {

	List<PaymentEntity> findByCreditNumberOrderByDateDescIdDesc(String creditNumber);

}
