package com.xhtd.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.xhtd.entity.Reservation;

import java.util.List;

public interface IReservationService extends IService<Reservation> {

    List<Reservation> queryUserReservations(Long userId);

    Boolean createReservation(Reservation reservation);

    Boolean cancelReservation(Long reservationId);
}
