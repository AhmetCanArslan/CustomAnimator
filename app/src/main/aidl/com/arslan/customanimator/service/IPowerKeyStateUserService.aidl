package com.arslan.customanimator.service;

interface IPowerKeyStateUserService {
    void destroy() = 16777114;
    boolean awaitPowerReleased(long timeoutMs) = 1;
}
