# 考勤辅助 Android 客户端开发手册

## 1. 项目目标

本项目是企业授权场景下的 Android 考勤辅助与设备值守客户端。第一阶段目标是完成定时提醒、打开目标应用、状态值守、无障碍页面识别、企业微信考勤入口导航和本地审计日志。

项目不实现伪造定位、伪造到岗、绕过企业规则、对抗检测或隐蔽远程控制。

## 2. 当前工程结构

```text
android-attendance-assistant/
  app/
    src/main/
      AndroidManifest.xml
      java/cn/daoer/attendanceassistant/
        MainActivity.java
        automation/
        core/
        receiver/
        service/
      res/
        drawable/
        values/
        xml/
  build.gradle
  settings.gradle
```

## 3. 模块说明

### 3.1 UI 配置模块

入口文件：`MainActivity.java`、`ScheduleActivity.java`

职责：

- 添加、编辑、删除任意数量的每日打卡时间
- 开启或关闭总规则及单个时间
- 开启随机时间浮动并设置前后 1～30 分钟范围
- 使用月历把今天或未来日期切换为红色休息日，并立即重排全部时间
- 显示下一次实际执行时间、基准时间、浮动偏移和精确定时权限状态
- 打开无障碍设置
- 启动前台值守服务
- 查看和清空本地审计日志

### 3.2 调度模块

入口文件：

- `core/DailyTime.java`
- `core/DailySchedule.java`
- `core/ScheduleStore.java`
- `core/ScheduleCodec.java`
- `core/AlarmIdentityPolicy.java`
- `core/NextOccurrencePolicy.java`
- `core/DeterministicJitterPolicy.java`
- `core/JitteredOccurrencePolicy.java`
- `core/AlarmEnvelopePolicy.java`
- `core/RestDayCodec.java`
- `core/RestDayPersistencePolicy.java`
- `core/SchedulePlanPolicy.java`
- `core/OccurrenceLedger.java`
- `core/AttendanceScheduler.java`
- `receiver/AttendanceAlarmReceiver.java`

职责：

- 将旧版单时间规则迁移为多时间列表
- 排序、去重并保存任意数量的提醒规则
- 为每个分钟时间分配稳定且无冲突的 `PendingIntent`
- 使用本地持久种子，按“基准日期＋基准分钟”生成稳定的每日随机偏移
- 保留基准日期处理跨午夜，并用配置指纹拒绝旧随机闹钟
- 只持久化红色休息日期，默认所有未标红日期正常打卡
- 在随机生成和碰撞处理前按 `nominalDateKey` 排除休息日
- 接收广播时再次检查休息日，防止已经进入发送队列的旧闹钟漏打卡
- 使用执行账本防止系统时间回拨后重复执行同一基准时段
- 将随机窗口纳入相邻时间最小间隔校验
- 使用 `AlarmManager` 分别设置每个启用时间
- Android 12 以后必须取得精确定时权限才注册后台自动打卡；未授权时在界面明确阻止启用
- 每项触发后只重新安排该项的下一天提醒
- 开机、改时间、改时区、应用升级和重新获得精确定时权限后恢复全部时间

### 3.3 前台值守服务

入口文件：`service/AttendanceForegroundService.java`

职责：

- 创建低优先级前台通知
- 保持可见值守状态
- 到点后打开企业微信
- 写入审计日志

### 3.4 无障碍状态识别

入口文件：`service/AttendanceAccessibilityService.java`

职责：

- 接收目标应用窗口变化事件
- 记录当前页面类名
- 点击企业微信“工作台”
- 查找并点击“考勤打卡/上下班打卡/打卡/考勤”等入口
- 到达普通打卡页后等待稳定，优先对可点击父节点执行 `ACTION_CLICK`
- 节点点击不可用时才使用受控坐标手势，并限制重试次数
- 只有出现新的明确成功页面且稳定后才返回桌面

测试自动打卡与多时间定时打卡复用同一条自动化链路。

### 3.5 审计日志

入口文件：`core/AuditLogStore.java`

职责：

- 记录用户操作、调度触发、服务启动、页面识别、异常降级等事件
- 当前使用 `SharedPreferences`
- 后续可替换为 Room 或 DataStore

### 3.6 页面适配插件

入口文件：

- `automation/WorkflowProcessor.java`
- `automation/ProcessorResult.java`

职责：

- 定义页面识别接口
- 后续可以为不同目标应用、不同页面版本增加独立 Processor
- Processor 建议只输出识别结果、提示文本和异常原因

## 4. 权限说明

| 权限 | 用途 |
| --- | --- |
| `POST_NOTIFICATIONS` | Android 13+ 显示值守通知 |
| `FOREGROUND_SERVICE` | 启动前台服务 |
| `FOREGROUND_SERVICE_DATA_SYNC` | Android 14+ 前台服务类型 |
| `SCHEDULE_EXACT_ALARM` | 尽量精确地触发每日提醒 |
| `RECEIVE_BOOT_COMPLETED` | 开机后恢复提醒规则 |
| `SYSTEM_ALERT_WINDOW` | 引导用户允许后台弹出目标应用；由用户在系统设置中手动授权 |
| `BIND_ACCESSIBILITY_SERVICE` | 无障碍服务声明，由用户手动授权 |

## 5. 构建说明

本目录是标准 Android Gradle 工程。

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

Windows 推荐使用 `scripts\build-debug.ps1`。脚本从 `JAVA_HOME`、`ANDROID_HOME`、`ANDROID_SDK_ROOT` 或标准 Android SDK 目录发现环境，并依次运行单元测试、APK 构建和链路静态校验。

## 6. 后续功能清单

- 本地日志改为 Room
- 增加日志导出
- 可选增加“按周末批量标休”和法定节假日模板（当前不自动假设周末休息）
- 增加更多企业微信页面版本的可插拔适配
- 增加设备本地异常通知

## 7. 测试计划

- Android 8 到 Android 15 兼容测试
- 小米、华为、OPPO、vivo、三星后台策略测试
- 锁屏、息屏、低电量、断网测试
- 企业微信未安装、版本更新、登录失效测试
- 无障碍服务被关闭后的提示测试
- 开机恢复提醒测试
- 时间浮动同日稳定、跨午夜、DST 与时钟回拨去重测试
- 修改浮动范围后旧闹钟广播拒绝测试
- 休息日多时段整日跳过、红绿恢复、连续长假和跨月测试
- 浮动跨午夜仍按基准归属日期判断休息测试
- 已登记旧广播在 Receiver 二次检查后拒绝启动服务测试
