package com.community.controller;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.community.common.Authz;
import com.community.common.ResidentAccess;
import com.community.common.Result;
import com.community.common.UserContext;
import com.community.entity.CommunityComment;
import com.community.entity.CommunityPost;
import com.community.mapper.ResidentProfileMapper;
import com.community.service.CommunityService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;

@RestController
@RequestMapping("/api/resident")
@DS("resident")
public class ResidentCommunityController {

    @Resource
    private CommunityService communityService;
    @Resource
    private ResidentProfileMapper residentProfileMapper;

    @GetMapping("/posts")
    public Result<?> posts() {
        Authz.requireResident();
        return Result.success(communityService.listPosts(UserContext.userId()));
    }

    @PostMapping("/posts")
    public Result<?> addPost(@RequestBody CommunityPost post) {
        ResidentAccess.requireCompleted(residentProfileMapper);
        communityService.addPost(post.getContent());
        return Result.success("已发布");
    }

    @GetMapping("/posts/{id}/comments")
    public Result<?> comments(@PathVariable Long id) {
        Authz.requireResident();
        return Result.success(communityService.listComments(id));
    }

    @PostMapping("/posts/{id}/comments")
    public Result<?> addComment(@PathVariable Long id, @RequestBody CommunityComment comment) {
        ResidentAccess.requireCompleted(residentProfileMapper);
        communityService.addComment(id, comment.getContent());
        return Result.success("评论成功");
    }

    @PostMapping("/posts/{id}/like")
    public Result<?> like(@PathVariable Long id) {
        ResidentAccess.requireCompleted(residentProfileMapper);
        return Result.success(communityService.toggleLike(id));
    }
}
