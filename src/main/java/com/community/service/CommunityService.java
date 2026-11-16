package com.community.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.community.common.BizException;
import com.community.common.UserContext;
import com.community.entity.CommunityComment;
import com.community.entity.CommunityPost;
import com.community.entity.PostLike;
import com.community.entity.SysUser;
import com.community.mapper.CommunityCommentMapper;
import com.community.mapper.CommunityPostMapper;
import com.community.mapper.PostLikeMapper;
import com.baomidou.dynamic.datasource.annotation.DS;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@DS("resident")
public class CommunityService {

    @Resource
    private CommunityPostMapper communityPostMapper;
    @Resource
    private CommunityCommentMapper communityCommentMapper;
    @Resource
    private PostLikeMapper postLikeMapper;
    @Resource
    private SysUserService sysUserService;

    public List<CommunityPost> listPosts(Long uid) {
        com.community.common.CommunityScope.requireHouse();
        List<CommunityPost> posts = communityPostMapper.selectList(
                new LambdaQueryWrapper<CommunityPost>().eq(CommunityPost::getStatus,1).orderByDesc(CommunityPost::getCreateTime));
        if (posts.isEmpty()) {
            return posts;
        }
        Map<Long, SysUser> users = sysUserService.mapByIds(posts.stream().map(CommunityPost::getUserId).collect(Collectors.toSet()));
        Set<Long> liked = postLikeMapper.selectList(new LambdaQueryWrapper<PostLike>()
                        .eq(PostLike::getUserId, uid)
                        .in(PostLike::getPostId, posts.stream().map(CommunityPost::getId).collect(Collectors.toSet())))
                .stream().map(PostLike::getPostId).collect(Collectors.toSet());
        for (CommunityPost post : posts) {
            post.setAuthorName(SysUserService.displayName(users.get(post.getUserId())));
            post.setLiked(liked.contains(post.getId()));
        }
        return posts;
    }

    public void addPost(String content) {
        String text = trimLen(content, 1000, "请输入发言内容");
        CommunityPost post = new CommunityPost();
        post.setUserId(UserContext.userId());
        post.setContent(text);
        post.setLikeCount(0);
        post.setStatus(1);
        post.setCreateTime(LocalDateTime.now());
        communityPostMapper.insert(post);
    }

    public List<CommunityComment> listComments(Long postId) {
        requireVisiblePost(postId);
        List<CommunityComment> comments = communityCommentMapper.selectList(
                new LambdaQueryWrapper<CommunityComment>().eq(CommunityComment::getPostId, postId).eq(CommunityComment::getStatus,1)
                        .orderByAsc(CommunityComment::getCreateTime));
        if (comments.isEmpty()) {
            return comments;
        }
        Map<Long, SysUser> users = sysUserService.mapByIds(comments.stream().map(CommunityComment::getUserId).collect(Collectors.toSet()));
        for (CommunityComment comment : comments) {
            comment.setAuthorName(SysUserService.displayName(users.get(comment.getUserId())));
        }
        return comments;
    }

    public void addComment(Long postId, String content) {
        requireVisiblePost(postId);
        if (communityPostMapper.selectById(postId) == null) {
            throw new BizException("动态不存在");
        }
        String text = trimLen(content, 500, "请输入评论");
        CommunityComment comment = new CommunityComment();
        comment.setPostId(postId);
        comment.setUserId(UserContext.userId());
        comment.setContent(text);
        comment.setStatus(1);
        comment.setCreateTime(LocalDateTime.now());
        communityCommentMapper.insert(comment);
    }

    @org.springframework.transaction.annotation.Transactional
    public int toggleLike(Long postId) {
        requireVisiblePost(postId);
        Long uid = UserContext.userId();
        CommunityPost post = communityPostMapper.selectById(postId);
        if (post == null) {
            throw new BizException("动态不存在");
        }
        PostLike exist = postLikeMapper.selectOne(new LambdaQueryWrapper<PostLike>()
                .eq(PostLike::getPostId, postId).eq(PostLike::getUserId, uid));
        if (exist == null) {
            PostLike like = new PostLike();
            like.setPostId(postId);
            like.setUserId(uid);
            postLikeMapper.insert(like);
            post.setLikeCount((post.getLikeCount() == null ? 0 : post.getLikeCount()) + 1);
        } else {
            postLikeMapper.deleteById(exist.getId());
            post.setLikeCount(Math.max(0, (post.getLikeCount() == null ? 0 : post.getLikeCount()) - 1));
        }
        communityPostMapper.updateById(post);
        return post.getLikeCount();
    }

    private void requireVisiblePost(Long id) {
        com.community.common.CommunityScope.requireHouse();
        CommunityPost post=communityPostMapper.selectById(id);
        if(post==null || post.getStatus()==null || post.getStatus()!=1) throw new BizException("动态不存在或已下架");
    }

    private String trimLen(String content, int max, String emptyMsg) {
        if (!StringUtils.hasText(content)) {
            throw new BizException(emptyMsg);
        }
        String text = content.trim();
        if (text.length() > max) {
            throw new BizException("内容不能超过 " + max + " 字");
        }
        return text;
    }
}
