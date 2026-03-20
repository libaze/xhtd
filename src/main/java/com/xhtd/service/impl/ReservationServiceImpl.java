package com.xhtd.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xhtd.entity.Reservation;
import com.xhtd.mapper.ReservationMapper;
import com.xhtd.service.IReservationService;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ReservationServiceImpl extends ServiceImpl<ReservationMapper, Reservation> implements IReservationService {

    @Override
    public List<Reservation> queryUserReservations(Long userId) {
        LambdaQueryWrapper<Reservation> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Reservation::getUserId, userId)
                .orderByDesc(Reservation::getCreateTime);
        return list(wrapper);
    }

    @Override
    public Boolean createReservation(Reservation reservation) {
        reservation.setCreateTime(LocalDateTime.now());
        reservation.setUpdateTime(LocalDateTime.now());
        reservation.setStatus(1);
        return save(reservation);
    }

    @Override
    public Boolean cancelReservation(Long reservationId) {
        Reservation reservation = getById(reservationId);
        if (reservation == null) {
            return false;
        }
        reservation.setStatus(0);
        reservation.setUpdateTime(LocalDateTime.now());
        return updateById(reservation);
    }

}
