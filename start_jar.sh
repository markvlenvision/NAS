#JDK环境变量
#export JAVA_HOME=/usr/local/jdk-17.0.21.0.3
#export CLASSPATH=.:$JAVA_HOME/lib
#export PATH=$PATH:$JAVA_HOME/bin

#日志乱码
#export JAVA_TOOL_OPTIONS=-Dfile.encoding=UTF8
export LANG="en_US.utf8"
export LC_ALL="en_US.utf8"

#设置参数
server_path="/volume1/Service/NAS"
server_name="NAS.jar"




# 结束进程
pkill -f "java.*${server_name}" 2>/dev/null || true
sleep 3

#jar包绝对路径
jar_file="${server_path}/${server_name}"

# 切换到服务目录，保证相对路径（如 ./logs）锚定在服务目录
cd "$server_path" || exit 1

rm -rf ./logs

nohup java \
-Dserver.port=8093 \
-Duser.timezone=GMT+08 \
-jar "$jar_file" \
--spring.profiles.active=prod \
--logging.file.path=./logs \
--conf-path=./sys.prod.conf \
>/dev/null 2>&1 &

