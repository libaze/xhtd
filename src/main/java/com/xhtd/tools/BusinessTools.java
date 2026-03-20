package com.xhtd.tools;

import com.xhtd.entity.Shop;
import com.xhtd.entity.Reservation;
import com.xhtd.service.IShopService;
import com.xhtd.service.IReservationService;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Component
@Slf4j
public class BusinessTools {

    @Autowired
    private IShopService shopService;

    @Autowired
    private IReservationService reservationService;

    @Tool("查询热门店铺信息，返回店铺名称、地址、评分、人均消费等详细信息")
    public String queryHotShops(
            @P("店铺类型，如：美食、KTV、丽人·美发、健身运动、按摩·足疗、美容SPA、亲子游乐、酒吧、轰趴馆、美睫·美甲等") String type,
            @P("页码，默认为 1") Integer page
    ) {
        try {
            List<Shop> shops = shopService.queryHotShops(type, page != null ? page : 1);
            if (shops == null || shops.isEmpty()) {
                return "未找到相关类型的店铺信息";
            }

            StringBuilder result = new StringBuilder();
            for (Shop shop : shops) {
                result.append("店铺ID：").append(shop.getId())
                      .append(", 店铺名称：").append(shop.getName())
                      .append(", 地址：").append(shop.getAddress())
                      .append(", 评分：").append(shop.getScore())
                      .append(", 人均消费：").append(shop.getAvgPrice())
                      .append(", 销量：").append(shop.getSold()).append("\n");
            }
            return result.toString();
        } catch (Exception e) {
            log.error("查询店铺失败", e);
            return "查询店铺失败，请稍后重试";
        }
    }

    @Tool("根据店铺 ID 查询具体店铺详情信息")
    public String queryShopDetail(
            @P("店铺的唯一标识 ID") Long shopId
    ) {
        try {
            Shop shop = shopService.getById(shopId);
            if (shop == null) {
                return "未找到该店铺信息";
            }
            return String.format("店铺名称：%s, 地址：%s, 评分：%s, 人均消费：%d, 销量：%d, 营业时间：%s",
                    shop.getName(), shop.getAddress(), shop.getScore(),
                    shop.getAvgPrice(), shop.getSold(), shop.getOpenHours());
        } catch (Exception e) {
            log.error("查询店铺详情失败", e);
            return "查询店铺详情失败，请稍后重试";
        }
    }

    @Tool("创建到店预约订单，需要用户提供姓名、手机号、店铺 ID、预约时间、人数")
    public String createReservation(
            @P("用户姓名") String userName,
            @P("用户手机号，用于接收预约确认信息") String userPhone,
            @P("要预约的店铺 ID") Long shopId,
            @P("预约时间，格式：yyyy-MM-dd HH:mm，例如：2026-03-25 19:00") String reservationTimeStr,
            @P("用餐人数，默认 1 人") Integer personCount
    ) {
        try {
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
            LocalDateTime reservationTime = LocalDateTime.parse(reservationTimeStr, formatter);

            Reservation reservation = new Reservation();
            reservation.setUserId(1L);
            reservation.setUserName(userName);
            reservation.setUserPhone(userPhone);
            reservation.setShopId(shopId);
            reservation.setReservationTime(reservationTime);
            reservation.setPersonCount(personCount);
            reservation.setRemark("智能客服预约");

            Boolean success = reservationService.createReservation(reservation);
            if (success) {
                return String.format("预约成功！预约信息：店铺 ID：%d, 时间：%s, 人数：%d人",
                        shopId, reservationTimeStr, personCount);
            } else {
                return "预约失败，请稍后重试";
            }
        } catch (Exception e) {
            log.error("创建预约失败", e);
            return "创建预约失败：" + e.getMessage();
        }
    }

    @Tool("查询用户的预约记录列表")
    public String queryUserReservations() {
        try {
            List<Reservation> reservations = reservationService.queryUserReservations(1L);
            if (reservations == null || reservations.isEmpty()) {
                return "您暂无预约记录";
            }

            StringBuilder result = new StringBuilder();
            for (Reservation r : reservations) {
                String status = r.getStatus() == 1 ? "有效" : "已取消";
                result.append("预约 ID：").append(r.getId())
                      .append(", 店铺：").append(r.getShopName())
                      .append(", 时间：").append(r.getReservationTime())
                      .append(", 人数：").append(r.getPersonCount())
                      .append(", 状态：").append(status).append("\n");
            }
            return result.toString();
        } catch (Exception e) {
            log.error("查询预约记录失败", e);
            return "查询预约记录失败";
        }
    }

    @Tool("取消预约订单，需要提供预约 ID")
    public String cancelReservation(
            @P("预约的唯一标识 ID") Long reservationId
    ) {
        try {
            Boolean success = reservationService.cancelReservation(reservationId);
            if (success) {
                return "预约已成功取消";
            } else {
                return "取消失败，请检查预约 ID 是否正确";
            }
        } catch (Exception e) {
            log.error("取消预约失败", e);
            return "取消预约失败：" + e.getMessage();
        }
    }
}
