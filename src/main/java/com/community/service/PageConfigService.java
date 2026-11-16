package com.community.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.community.entity.PageConfig;
import com.community.mapper.PageConfigMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.annotation.Resource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class PageConfigService {

    @Resource
    private PageConfigMapper pageConfigMapper;

    public Map<String, String> site() {
        Map<String, String> map = new HashMap<>();
        map.put("siteTitle", "智慧社区服务系统");
        map.put("siteSubtitle", "安居于此，服务相随");
        for (PageConfig config : listConfig()) {
            if (config.getConfigKey() != null && StringUtils.hasText(config.getConfigValue())) {
                map.put(config.getConfigKey(), config.getConfigValue());
            }
        }
        return map;
    }

    public void ensureConfig(String key, String def) {
        if (find(key) == null) {
            saveConfig(key, def);
        }
    }

    public List<PageConfig> listConfig() {
        return pageConfigMapper.selectList(null);
    }

    private String configValue(String key, String def) {
        PageConfig exist = find(key);
        if (exist == null || !StringUtils.hasText(exist.getConfigValue())) {
            return def;
        }
        return exist.getConfigValue();
    }

    public void saveConfig(String key, String value) {
        PageConfig exist = find(key);
        if (exist == null) {
            PageConfig config = new PageConfig();
            config.setConfigKey(key);
            config.setConfigValue(value);
            pageConfigMapper.insert(config);
        } else {
            exist.setConfigValue(value);
            pageConfigMapper.updateById(exist);
        }
    }

    public int intConfig(String key, int def) {
        try {
            return Integer.parseInt(configValue(key, String.valueOf(def)).trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private PageConfig find(String key) {
        return pageConfigMapper.selectOne(new LambdaQueryWrapper<PageConfig>().eq(PageConfig::getConfigKey, key));
    }
}
