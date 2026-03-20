package com.xhtd.utils;

public interface ILock {
    boolean tryLock(Long timeoutSec);
    void unLock();
}
