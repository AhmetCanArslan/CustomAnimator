package com.arslan.customanimator.service;

interface ITaskStackUserService {
    void destroy() = 16777114;
    boolean register(IBinder listener) = 1;
    boolean unregister(IBinder listener) = 2;
}
