package com.xhtd.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xhtd.dto.Result;
import com.xhtd.dto.ScrollResult;
import com.xhtd.dto.UserDTO;
import com.xhtd.entity.Blog;
import com.xhtd.entity.Follow;
import com.xhtd.entity.User;
import com.xhtd.mapper.BlogMapper;
import com.xhtd.service.IBlogService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xhtd.service.IBloomFilterService;
import com.xhtd.service.IFollowService;
import com.xhtd.service.IUserService;
import com.xhtd.utils.MultiLevelCacheClient;
import com.xhtd.utils.RedisConstants;
import com.xhtd.utils.SystemConstants;
import com.xhtd.utils.UserHolder;
import jakarta.annotation.Resource;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static com.xhtd.utils.RedisConstants.*;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
public class BlogServiceImpl extends ServiceImpl<BlogMapper, Blog> implements IBlogService {

    @Resource
    private IUserService userService;
    @Autowired
    private IFollowService followService;
    @Autowired
    private StringRedisTemplate stringRedisTemplate;
    @Autowired
    private IBloomFilterService bloomFilterService;
    @Autowired
    private MultiLevelCacheClient multiLevelCacheClient;

    @Override
    public Result queryBlogById(Long id) {
        // 布隆过滤器拦截 - 防止缓存穿透
        if (!bloomFilterService.containsBlogId(id)) {
            return Result.fail("数据不存在");
        }

        // 使用多级缓存查询热门博客
        String key = RedisConstants.HOT_BLOG_KEY + id;
        Blog blog = multiLevelCacheClient.queryMultiLevel(
            key,
            Blog.class,
            id,
            this::getById,
            BLOG_BASE_TTL,
            TimeUnit.MINUTES
        );

        if (blog == null) {
            return Result.fail("数据不存在");
        }

        UserDTO userDTO = UserHolder.getUser();
        Double score = stringRedisTemplate.opsForZSet().score(BLOG_LIKED_KEY + blog.getId(), userDTO.getId().toString());
        if (score != null) {
            blog.setIsLike(true);
        }
        return Result.ok(blog);
    }

    @Override
    public Result queryHotBlog(Integer current) {
        // 根据用户查询
        Page<Blog> page = query()
                .orderByDesc("liked")
                .page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        // 获取当前页数据
        List<Blog> records = page.getRecords();
        // 查询用户
        records.forEach(blog ->{
            Long userId = blog.getUserId();
            User user = userService.getById(userId);
            blog.setName(user.getNickName());
            blog.setIcon(user.getIcon());
            Double score = stringRedisTemplate.opsForZSet().score(BLOG_LIKED_KEY + blog.getId(), userId.toString());
            if (score != null) {
                blog.setIsLike(true);
            }
        });
        return Result.ok(records);
    }

    @Override
    public void processLikeBlog(Long id) {
        UserDTO user = UserHolder.getUser();
        Long userId = user.getId();
        String key = BLOG_LIKED_KEY + id;
        Double score = stringRedisTemplate.opsForZSet().score(key, userId.toString());
        if (score != null) {
            boolean isSuccess = update().setSql("liked = liked - 1").eq("id", id).update();
            if (isSuccess) {
                stringRedisTemplate.opsForZSet().remove(key, userId.toString());
            }
        } else {
            boolean isSuccess = update().setSql("liked = liked + 1").eq("id", id).update();
            if (isSuccess) {
                stringRedisTemplate.opsForZSet().add(key, userId.toString(), System.currentTimeMillis());
            }
        }
    }

    @Override
    public Result queryBlogLikes(Long id) {
        Set<String> top5 = stringRedisTemplate.opsForZSet().range(BLOG_LIKED_KEY + id, 0, 4);
        if (top5 == null || top5.isEmpty()) {
            return Result.ok(new ArrayList<>());
        }
        List<Long> ids = top5.stream().map(Long::valueOf).toList();
        String ids_str = StrUtil.join(",", ids);
        // 批量查询并保持顺序
        List<UserDTO> userDTOS = userService.listByIds(ids)
                .stream()
                .map(user -> {
                    UserDTO userDTO = new UserDTO();
                    BeanUtils.copyProperties(user, userDTO);
                    return userDTO;
                })
                // 按照传入的 ID 顺序排序（在内存中排序，更安全）
                .sorted(Comparator.comparingInt(u -> ids.indexOf(u.getId())))
                .toList();
        return Result.ok(userDTOS);
    }

    @Override
    public Result saveBlog(Blog blog) {
        // 获取登录用户
        UserDTO user = UserHolder.getUser();
        blog.setUserId(user.getId());
        // 保存探店博文
        boolean isSuccess = save(blog);
        if (isSuccess) {
            // 同步更新布隆过滤器
            bloomFilterService.addBlogIdToBloomFilter(blog.getId());

            // 查询笔记作者的所有粉丝
            List<Follow> follows = followService.query().eq("follow_user_id", user.getId()).list();
            // 推送笔记 id 给所有粉丝
            for (Follow follow : follows) {
                Long userId = follow.getUserId();
                stringRedisTemplate.opsForZSet().add(FEED_KEY + userId, blog.getId().toString(), System.currentTimeMillis());
            }
        }
        // 返回 id
        return Result.ok(blog.getId());
    }

    @Override
    public Result queryBlogOfFollow(Long max, Integer offset) {
        UserDTO userDTO = UserHolder.getUser();
        Long userId = userDTO.getId();
        String key = FEED_KEY + userId;
        Set<ZSetOperations.TypedTuple<String>> typedTuples = stringRedisTemplate.opsForZSet()
                .reverseRangeByScoreWithScores(key, 0, max, offset, 2);
        if (typedTuples == null || typedTuples.isEmpty()) {
            return Result.ok(new ArrayList<>());
        }
        ArrayList<Object> ids = new ArrayList<>(typedTuples.size());
        long minTime = 0;
        int offsetCount = 1;
        for (ZSetOperations.TypedTuple<String> typedTuple : typedTuples) {
            String blogId = typedTuple.getValue();
            ids.add(Long.valueOf(blogId));
            long time = typedTuple.getScore().longValue();
            if (time == minTime) {
                offsetCount++;
            } else {
                minTime = time;
                offsetCount = 1;
            }
        }
        String ids_str = StrUtil.join(",", ids);
        List<Blog> blogs = query().in("id", ids).last("ORDER BY FIELD(id , " + ids_str + ")").list();
        blogs.forEach(blog -> {
            Long _userId = blog.getUserId();
            User user = userService.getById(_userId);
            blog.setName(user.getNickName());
            blog.setIcon(user.getIcon());
            Double score = stringRedisTemplate.opsForZSet().score(BLOG_LIKED_KEY + blog.getId(), userId.toString());
            if (score != null) {
                blog.setIsLike(true);
            }
        });

        ScrollResult result = new ScrollResult();
        result.setList(blogs);
        result.setOffset(offsetCount);
        result.setMinTime(minTime);
        return Result.ok(result);
    }
}
