#JDK环境变量
#export JAVA_HOME=/usr/local/jdk-17.0.21.0.3
#export CLASSPATH=.:$JAVA_HOME/lib
#export PATH=$PATH:$JAVA_HOME/bin


server_name="NAS.jar"

# 结束进程
pkill -f "java.*${server_name}" 2>/dev/null || true
sleep 1