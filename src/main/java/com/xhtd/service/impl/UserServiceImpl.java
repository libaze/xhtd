package com.xhtd.service.impl;


import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.lang.UUID;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xhtd.dto.LoginFormDTO;
import com.xhtd.dto.Result;
import com.xhtd.dto.UserDTO;
import com.xhtd.entity.User;
import com.xhtd.mapper.UserMapper;
import com.xhtd.service.IUserService;
import com.xhtd.utils.RegexUtils;
import com.xhtd.utils.UserHolder;
import jakarta.servlet.http.HttpSession;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.connection.BitFieldSubCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static com.xhtd.utils.RedisConstants.*;

/**
 * <p>
 * 服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Slf4j
@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {
    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Override
    public Result sendCode(String phone, HttpSession session) {
        if(!RegexUtils.isPhoneInvalid(phone)){
            String code = RandomUtil.randomString(6);
            stringRedisTemplate.opsForValue().set(LOGIN_CODE_KEY + phone, code);
            stringRedisTemplate.expire(LOGIN_CODE_KEY + phone, LOGIN_CODE_TTL, TimeUnit.MINUTES);
            log.info("发送验证码成功，验证码为：{}", code);
            return Result.ok();
        } else {
            return Result.fail("手机号格式错误！");
        }
    }

    @Override
    public Result login(LoginFormDTO loginForm, HttpSession session) {
        String phone = loginForm.getPhone();
        if(phone == null || RegexUtils.isPhoneInvalid(phone)) {
            return Result.fail("手机号格式错误！");
        }
        String code = loginForm.getCode();
        String password = loginForm.getPassword();
        if(code != null) {
            String cacheCode = stringRedisTemplate.opsForValue().getAndDelete(LOGIN_CODE_KEY + phone);
            if(cacheCode == null || !cacheCode.equals(code)){
                return Result.fail("验证码错误！");
            }
            User user = query().eq("phone", phone).one();
            if(user == null){
                user = createUserWithPhone(phone);
            }
            String token = UUID.randomUUID().toString(true);
            log.info("用户登录成功，生成token：{}", token);
            UserDTO userDTO = new UserDTO();
            BeanUtil.copyProperties(user, userDTO);
            Map<String, Object> userMap = BeanUtil.beanToMap(userDTO, new HashMap<>(), CopyOptions.create()
                    .setIgnoreNullValue(true).
                    setFieldValueEditor((fieldName, fieldValue) -> fieldValue.toString())
            );
            log.info("用户信息：{}", userMap);
            stringRedisTemplate.opsForHash().putAll(LOGIN_USER_KEY + token, userMap);
            stringRedisTemplate.expire(LOGIN_USER_KEY + token, LOGIN_USER_TTL, TimeUnit.SECONDS);
            return Result.ok(token);
        } else if (password != null) {
            User user = query().eq("phone", phone).one();
            if(user == null){
                user = createUserWithPhone(phone);
                user.setPassword(password);
            } else {
                if(!user.getPassword().equals(password)){
                    return Result.fail("密码错误！");
                }
            }
            String token = UUID.randomUUID().toString(true);
            log.info("用户登录成功，生成token：{}", token);
            UserDTO userDTO = new UserDTO();
            BeanUtil.copyProperties(user, userDTO);
            Map<String, Object> userMap = BeanUtil.beanToMap(userDTO, new HashMap<>(), CopyOptions.create()
                    .setIgnoreNullValue(true).
                    setFieldValueEditor((fieldName, fieldValue) -> fieldValue.toString())
            );
            log.info("用户信息：{}", userMap);
            stringRedisTemplate.opsForHash().putAll(LOGIN_USER_KEY + token, userMap);
            stringRedisTemplate.expire(LOGIN_USER_KEY + token, LOGIN_USER_TTL, TimeUnit.SECONDS);
            return Result.ok(token);
        }
        return Result.fail("登录失败！");
    }

    @Override
    public Result me() {
        UserDTO user = UserHolder.getUser();
        log.info("用户信息：{}", user);
        return Result.ok(user);
    }

    @Override
    public Result logout() {
        // stringRedisTemplate.opsForHash().delete();

        return Result.ok();
    }

    @Override
    public Result sign() {
        UserDTO userDTO = UserHolder.getUser();
        Long userId = userDTO.getId();

        LocalDateTime now = LocalDateTime.now();
        String format = now.format(DateTimeFormatter.ofPattern(":yyyyMM"));

        String key = USER_SIGN_KEY + userId + format;

        int dayOfMonth = now.getDayOfMonth();
        stringRedisTemplate.opsForValue().setBit(key, dayOfMonth - 1, true);
        return Result.ok();
    }

    @Override
    public Result signCount() {
        UserDTO userDTO = UserHolder.getUser();
        Long userId = userDTO.getId();

        LocalDateTime now = LocalDateTime.now();
        String format = now.format(DateTimeFormatter.ofPattern(":yyyyMM"));

        String key = USER_SIGN_KEY + userId + format;

        int dayOfMonth = now.getDayOfMonth();
        List<Long> bitField = stringRedisTemplate.opsForValue().bitField(key,
                BitFieldSubCommands.create().get(BitFieldSubCommands.BitFieldType.unsigned(dayOfMonth)).valueAt(0)
        );
        if(bitField == null || bitField.isEmpty()) {
            return Result.ok(0);
        }
        Long number = bitField.get(0);
        if (number == null || number == 0L) {
            return Result.ok(0);
        }
        int count = 0;
        while (true) {
            if ((number & 1) == 0) {
                break;
            } else {
                count++;
            }
            number >>>= 1;
        }
        return Result.ok(count);
    }

    private User createUserWithPhone(String phone) {
        User user = new User();
        user.setPhone(phone);
        user.setNickName("user_" + RandomUtil.randomString(10))
        .setCreateTime(LocalDateTime.now())
        .setUpdateTime(LocalDateTime.now());
        save(user);
        return user;
    }
}
