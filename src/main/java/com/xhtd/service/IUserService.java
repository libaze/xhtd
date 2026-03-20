package com.xhtd.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.xhtd.dto.LoginFormDTO;
import com.xhtd.dto.Result;
import com.xhtd.entity.User;
import jakarta.servlet.http.HttpSession;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
public interface IUserService extends IService<User> {

    Result sendCode(String phone, HttpSession session);

    Result login(LoginFormDTO loginForm, HttpSession session);

    Result me();

    Result logout();

    Result sign();

    Result signCount();
}
