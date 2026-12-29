# Lords Of Kings — Student 4 任务1–11更新包（2026-12-29）
本包是增量补丁，不是全量替换项目。

## 安装
1. 组长先提交 Stage11A 并更新 origin/develop；若暂未集成，不影响本包代码，但正式GUI联测须更新。
2. Student 4 在独立、无未提交修改的工作区操作。git fetch origin；git switch feature/persistence；git status；git merge --ff-only origin/develop。若快进失败请联系组长，勿强制重置。
3. 解压本包到 D:\TwinFront-Student4-Final，在PowerShell执行：
    powershell -NoProfile -ExecutionPolicy Bypass -File "D:\TwinFront-Student4-Final\Install-Student4-Final.ps1" -ProjectRoot "D:\TwinFront"
    cd D:\TwinFront
    mvn clean install
    git diff --stat
    git status --short
安装器检查分支、地图/平衡校验基线、SHA-256，冲突停止，备份后复制；不自动提交或推送，不覆盖地图、配置、UI、素材、GameEngine。

## 交付
- Shared最新配置、地图及模型从develop继承。禁止用旧全量ZIP覆盖。
- 更新本地JSON设置、FR-066生命周期、JUnit、真实本地TCP与400单位纯引擎基准（Student4PeakBenchmark，test sources）。
- docs 中有测试报告、31项AC矩阵、数据/接口、性能验收、任务与交接清单；evidence/student4中有实测日志。
- RoomService由Student3维护，先复核后合并。实际Windows Maven、GUI、ECS/400单位FPS测试仍待团队实测；不要补写通过。

## 复现本地400单位纯引擎测试（Windows）
在完整 mvn clean install 成功后运行以下命令；运行约60秒，另需准备负载时间。仅用于测试环境，日志不能冒充云端或GUI数据。
    mvn -pl server dependency:build-classpath "-Dmdep.outputFile=target/student4-classpath.txt" "-DincludeScope=test"
    $deps = (Get-Content .\server\target\student4-classpath.txt -Raw).Trim()
    $cp = "server\target\test-classes;server\target\classes;$deps"
    java -Xmx1g -cp $cp com.twinfront.server.game.Student4PeakBenchmark 1200
将真实输出另存为 evidence/student4/windows-peak.log，不覆盖本包原始日志。

## 提交
    git add client/src/main/java/com/twinfront/client/settings/
    git add client/src/test/java/com/twinfront/client/settings/
    git add server/src/main/java/com/twinfront/server/RoomService.java
    git add server/src/main/java/com/twinfront/server/lifecycle/
    git add server/src/test/java/com/twinfront/server/lifecycle/
    git add server/src/test/java/com/twinfront/server/RoomRetentionTcpTest.java
    git add server/src/test/java/com/twinfront/server/game/Student4PeakBenchmark.java
    git add docs/Student4-*
    git add evidence/student4/
    git add README-STUDENT4-FINAL.md
    git diff --cached --stat
    git commit -m "feat: align Student 4 data lifecycle and regression with integrated baseline"
    git push origin feature/persistence
发真实提交号、日志及未完项给组长。不要 git add . 或强制推送覆盖团队工作。
