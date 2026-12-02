package com.arslan.customanimator.service;

import com.arslan.customanimator.service.IHotspotListener;

interface IHotspotUserService {
    void destroy() = 16777114;
    String getStateJson() = 1;
    String applyConfig(String configJson) = 2;
    String setHotspotEnabled(boolean enabled) = 3;
    void setListener(IHotspotListener listener) = 4;
}
