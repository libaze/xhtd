package com.xhtd.controller;


import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xhtd.annotation.RateLimit;
import com.xhtd.dto.Result;
import com.xhtd.dto.UserDTO;
import com.xhtd.entity.Blog;
import com.xhtd.service.IBlogService;
import com.xhtd.utils.SystemConstants;
import com.xhtd.utils.UserHolder;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;


import java.util.List;

/**
 * <p>
 * 前端控制器
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@RestController
@RequestMapping("/blog")
public class BlogController {

    @Resource
    private IBlogService blogService;

    @PostMapping
    public Result saveBlog(@RequestBody Blog blog) {
        return blogService.saveBlog(blog);
    }

    @PutMapping("/like/{id}")
    public Result likeBlog(@PathVariable("id") Long id) {
        // 修改点赞数量
        blogService.processLikeBlog(id);
        return Result.ok();
    }

    @GetMapping("/of/me")
    public Result queryMyBlog(@RequestParam(value = "current", defaultValue = "1") Integer current) {
        // 获取登录用户
        UserDTO user = UserHolder.getUser();
        // 根据用户查询
        Page<Blog> page = blogService.query()
                .eq("user_id", user.getId()).page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        // 获取当前页数据
        List<Blog> records = page.getRecords();
        return Result.ok(records);
    }


    /**
     * 查询热门博客
     * 限流策略：按 IP 限流
     * 时间窗口：60 秒，最多允许 20 次请求
     */
    @GetMapping("/hot")
    @RateLimit(
            key = "hot-blog",
            timeWindow = 60,
            maxRequests = 20,
            dimension = RateLimit.LimitDimension.IP,
            message = "浏览速度太快了，休息一下吧"
    )
    public Result queryHotBlog(@RequestParam(value = "current", defaultValue = "1") Integer current) {
        return blogService.queryHotBlog(current);
    }

    /**
     * 根据 ID 查询博客
     * 限流策略：按用户 ID 限流
     * 时间窗口：30 秒，最多允许 10 次请求
     */
    @GetMapping("/{id}")
    @RateLimit(
            key = "blog-detail",
            timeWindow = 30,
            maxRequests = 10,
            dimension = RateLimit.LimitDimension.USER_ID,
            message = "访问太频繁啦"
    )
    public Result queryBlogById(@PathVariable("id") Long id) {
        return blogService.queryBlogById(id);
    }

    @GetMapping("/likes/{id}")
    public Result queryBlogLikes(@PathVariable("id") Long id) {
        return blogService.queryBlogLikes(id);
    }

    @GetMapping("/of/user")
    public Result queryBlogByUserId(
            @RequestParam(value = "current", defaultValue = "1") Integer current,
            @RequestParam("id") Long id) {
        // 根据用户查询
        Page<Blog> page = blogService.query()
                .eq("user_id", id).page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        // 获取当前页数据
        List<Blog> records = page.getRecords();
        return Result.ok(records);
    }

    @GetMapping("/of/follow")
    public Result queryBlogOfFollow(
            @RequestParam("lastId") Long max, @RequestParam(value = "offset", defaultValue = "0") Integer offset) {
        return blogService.queryBlogOfFollow(max, offset);
    }
}
