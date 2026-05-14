package com.seu.tap.common.enums;

/**
 * 服务生命周期状态机(对应论文 4.1.2 图 4-4)。
 *
 *    +--------+   register()    +----------+   ok    +---------+
 *    |STOPPED |---------------> | STARTING |-------->| RUNNING |
 *    +--------+                 +----------+         +---------+
 *        ^                          | fail               | unregister()
 *        |                          v                    v
 *        |                       +--------+          +----------+
 *        +-----------------------| FAILED |<---------| STOPPING |
 *                                +--------+   fail   +----------+
 */
public enum ServiceStatus {
    STOPPED,
    STARTING,
    RUNNING,
    STOPPING,
    FAILED
}
