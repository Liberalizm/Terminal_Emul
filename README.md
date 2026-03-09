# Remote shell execution

This project presents the serverside service, that allows to request execution of the shell commands using web api.

## Build

```bash
./gradlew build
```

## Run

```bash
./gradlew run
```
Now you good to go.

## API endpoints
- `GET /` - returns help massage
- `POST /api/execute` - queues the command for execution
- `GET /api/queue` - lists all commands (executed and queued)
- `GET /api/status` - get current status of the command. Use `?id=<command_id>` to get status of specific command
- `GET /api/log` - get logs of the command. Use `?id=<command_id>` to get logs of specific command
- `DELETE /api/cancel` - cancel command execution. Use `?id=<command_id>` to cancel specific command

## Execution reqest:

| Field            | Type   | Required  | Description                                       |
|:-----------------|:-------|:----------|:--------------------------------------------------|
| `command`        | String | **Yes**   | The shell command to execute.                     |
| `user`           | String | No        | The user to run the command as (uses `sudo -u`).  |
| `workingDir`     | String | No        | The directory where the command will be executed. |
| `maxCpuLoad`     | Double | No        | Maximum allowed CPU load (default: `1.0`).        |
| `maxMemoryUsage` | Double | No        | Maximum allowed memory usage (default: `1.0`).    |
| `timeoutMs`      | Long   | No        | Execution timeout in milliseconds.                |

You can use next example to test the service:
```bash
curl -X POST http://localhost:8080/api/execute \
     -H "Content-Type: application/json" \
     -d '{
           "command": "ls -la",
           "workingDir": "/tmp",
           "timeoutMs": 5000
         }'
```
Back you will recive the command id. It could be used in case of reciving deteled inforamtion about command execution.

## Read logs

To read logs of the command execution you can use next example:
```bash
curl -X GET "http://localhost:8080/api/log?id=<command_id>"
```

You may see something like this:

```terminaloutput
{"logs":"total 0\ndrwxrwxrwt  6 root             wheel  192 Mar  6 12:48 .\ndrwxr-xr-x  6 root             wheel  192 Mar  6 12:45 ..\ndrwxrwxrwx@ 4 ivan.voevodskiy  wheel  128 Mar  6 12:47 .dotnet\ndrwxrwxrwt@ 6 ivan.voevodskiy  wheel  192 Mar  6 12:47 boost_interprocess\ndrwx------  3 ivan.voevodskiy  wheel   96 Mar  6 12:46 com.apple.launchd.30DDkbdV5E\ndrwxr-xr-x  2 root             wheel   64 Mar  6 12:45 powerlog"}
```

To read stutus of the command execution you can use next example:
```bash
curl -X GET "http://localhost:8080/api/status?id=<command_id>"
```
