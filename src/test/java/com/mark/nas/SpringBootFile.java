package com.mark.nas;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;

/**
 * 描述：生成 Controller、Service、ServiceImpl等文件
 * 版本：
 * V 0.0.2  新增 生成 ServiceImplTest UT 文件 的方法
 * V 0.0.3  修复 注解类名不能生成驼峰的bug
 * V 0.0.4  修复 ServiceTest UT 文件 Lion地址 错误
 * V 0.0.5  新增 多个type类型可用逗号隔开
 * V 0.0.6  修复 ServiceImpl dao层包路径错误
 * V 0.0.7  修复 提示信息错误
 * V 0.0.8  修复 代码不规范
 * V 0.0.9  新增 文件夹创建
 * V 1.0.0  新增 配置文件夹创建
 * V 1.0.1  新增 配置文件创建
 * V 1.0.2  新增 简化配置
 * V 1.0.3  修复 jdk17下语法错误
 * V 1.0.4  增加 分布式项目配置
 * V 1.0.5  增加 packageName配置
 *
 */
public class SpringBootFile {
    /**
     * type：all（创建所有，包含如下）
     * Controller,Service,ServiceImpl,Repository,RepositoryImpl,ServiceTest,yml,log
     * description：描述
     * fileName：文件名,驼峰,首字母大写(文件前缀即可，Controller、Service、ServiceImpl... 后缀会自动补齐)
     * author：署名
     * packagePath：包路径(com.mark.music)
     */
    private static String type = "Service,ServiceImpl";
    private static String fileName = "TemplateCaptchaOcr";
    private static final String description = "纯Java验证码识别";
    private static final String author = "markvlenvision";
    private static final String packageName = "com.mark.nas";

    //分布式项目名称，单应用项目不填
    private static final String subProject = "";


    //不配置
    private static final String srcPath = "/src/main/java/";
    private static final String srcPathTest = "/src/test/java/";
    //private static final String packageName = SpringBootFile.class.getPackage().getName();
    private static final String packagePath = packageName.replace(".", "/");
    private static final String packages = "common,config,entity/request,entity/response,util,dao/mapper";


    //windows 可能需要配置，项目路径：E:/workspace/.../...
    private static final String projectPath = System.getProperty("user.dir") + subProject;
    private static final String projectName = projectPath.substring(projectPath.lastIndexOf("/") + 1);
    private static final String filePath = projectPath + srcPath + packagePath;
    private static final String fileTestPath = projectPath + srcPathTest + packagePath;
    private static ClassBuffer classBuffer = null;


    public static void main(String[] args) throws Exception {
        System.out.println("开始创建");

        if ("all".equals(type)) {
            List<String> list = new ArrayList<String>();
            list.add("Controller");
            list.add("Service");
            list.add("ServiceImpl");
            list.add("Repository");
            list.add("RepositoryImpl");
            //list.add("ServiceTest");
            for (String str : list) {
                type = str;
                create();
            }
        } else if (type.contains(",")) {
            String[] typeArr = type.split(",");
            for (String str : typeArr) {
                type = str;
                create();
            }
        } else {
            create();
        }
        String[] packageArr = packages.split(",");
        for (String name : packageArr) {
            createPath(filePath + "/" + name + "/");
        }
        createPath(projectPath + "/src/main/resources/mapper/");

        System.out.println("创建完成");
    }

    private static void create() throws Exception {
        if ("Controller".equals(type)) {
            classBuffer = createController();
        } else if ("Service".equals(type)) {
            classBuffer = createService();
        } else if ("ServiceImpl".equals(type)) {
            classBuffer = createServiceImpl();
        } else if ("Repository".equals(type)) {
            classBuffer = createRepository();
        } else if ("RepositoryImpl".equals(type)) {
            classBuffer = createRepositoryImpl();
        } else if ("ServiceTest".equals(type)) {
            classBuffer = createServiceTest();
        } else if ("yml".equals(type)) {
            classBuffer = createYml();
        } else if ("log".equals(type)) {
            classBuffer = createLogback();
        } else {
            System.out.println("未知类型");
        }


        createFile();


    }

    private static void createFile() throws Exception {
        if (classBuffer.file.exists()) {
            System.out.println("       ㄨ  " + fileName + type + " 文件已经存在");
        } else {
            //创建文件
            if (classBuffer.file.createNewFile()) {
                //创建class or interface
                StringBuffer buffer1 = writeClassOrInterface(classBuffer.buffer);
                //创建输出流输出到文件
                FileOutputStream fs = new FileOutputStream(classBuffer.file);
                //创建打印对象将字符写入输出流
                PrintWriter pw = new PrintWriter(fs);
                //将字符写入输出流
                pw.write(buffer1.toString());
                //强制将缓冲全部输出到指定文件
                pw.flush();
                pw.close();
                System.out.println("       √  " + fileName + type + " 创建成功");
            }

        }
    }


    private static ClassBuffer createYml() {
        fileName = "application.";
        String controllerPath = projectPath + "/src/main/resources/";
        createPath(controllerPath);
        File file = new File(controllerPath + "application-dev.yml");
        StringBuffer buffer = new StringBuffer();
        classBuffer = new ClassBuffer(file, buffer);
        return classBuffer;
    }

    private static ClassBuffer createLogback() {
        fileName = "logback-spring.";
        String controllerPath = projectPath + "/src/main/resources/";
        createPath(controllerPath);
        File file = new File(controllerPath + "logback-spring.xml");
        StringBuffer buffer = new StringBuffer();
        classBuffer = new ClassBuffer(file, buffer);
        return classBuffer;
    }

    private static ClassBuffer createController() {
        String controllerPath = filePath + "/controller/";
        createPath(controllerPath);
        File file = new File(controllerPath + fileName + "Controller.java");
        StringBuffer buffer = new StringBuffer();
        classBuffer = new ClassBuffer(file, buffer);
        return classBuffer;
    }


    private static ClassBuffer createService() {
        String servicePath = filePath + "/service/";
        createPath(servicePath);
        File file = new File(servicePath + fileName + "Service.java");
        StringBuffer buffer = new StringBuffer();
        classBuffer = new ClassBuffer(file, buffer);
        return classBuffer;
    }

    private static ClassBuffer createServiceImpl() {
        String serviceImplPath = filePath + "/service/impl/";
        createPath(serviceImplPath);
        File file = new File(serviceImplPath + fileName + "ServiceImpl.java");
        StringBuffer buffer = new StringBuffer();
        classBuffer = new ClassBuffer(file, buffer);
        return classBuffer;
    }

    private static ClassBuffer createRepository() {
        String serviceImplPath = filePath + "/dao/";
        createPath(serviceImplPath);
        File file = new File(serviceImplPath + fileName + "Repository.java");
        StringBuffer buffer = new StringBuffer();
        classBuffer = new ClassBuffer(file, buffer);
        return classBuffer;
    }

    private static ClassBuffer createRepositoryImpl() {
        String serviceImplPath = filePath + "/dao/impl/";
        createPath(serviceImplPath);
        File file = new File(serviceImplPath + fileName + "RepositoryImpl.java");
        StringBuffer buffer = new StringBuffer();
        classBuffer = new ClassBuffer(file, buffer);
        return classBuffer;
    }

    private static ClassBuffer createServiceTest() {
        String serviceTestPath = fileTestPath + "/service/impl/";
        createPath(serviceTestPath);
        File file = new File(serviceTestPath + fileName + "ServiceImplTest.java");
        StringBuffer buffer = new StringBuffer();
        classBuffer = new ClassBuffer(file, buffer);
        return classBuffer;
    }


    private static StringBuffer writeClassOrInterface(StringBuffer buffer) {
        if ("Controller".equals(type)) {
            buffer.append("package ").append(packageName).append(".controller;\n");
            buffer.append("\n");
            buffer.append("import lombok.extern.slf4j.Slf4j;\n");
            buffer.append("import org.springframework.beans.factory.annotation.Autowired;\n");
            buffer.append("import org.springframework.web.bind.annotation.*;\n");
            buffer.append("import ").append(packageName).append(".service.").append(fileName).append("Service;\n");
            buffer.append("\n");
            buffer.append("import javax.servlet.http.HttpServletRequest;\n");
            buffer.append("\n");
            buffer.append("import static org.springframework.web.bind.annotation.RequestMethod.GET;\n");
            buffer.append("\n");
            writeOwner(buffer);
            buffer.append("@Slf4j\n");
            buffer.append("@RestController\n");
            buffer.append("public class ").append(fileName).append("Controller {\n");
            buffer.append("    @Autowired\n");
            buffer.append("    private ").append(fileName).append("Service ").append(lowerFirstCapse()).append("Service;\n");
            buffer.append("\n");
            buffer.append("    @RequestMapping(value = \"/{id}/get").append(fileName).append("\", method = GET, headers = \"Accept=application/json\")\n");
            buffer.append("    public String get").append(fileName).append("(@PathVariable(\"id\") String id,\n");
            buffer.append("                           @RequestParam(value = \"type\",required = true) String type,\n");
            buffer.append("                           @RequestBody String json,\n");
            buffer.append("                           HttpServletRequest request){\n");
            buffer.append("        return \"ok\";\n");
            buffer.append("    }\n");

        } else if ("Service".equals(type)) {
            buffer.append("package ").append(packageName).append(".service;\n");
            writeOwner(buffer);
            buffer.append("public interface ").append(fileName).append("Service {");

        } else if ("ServiceImpl".equals(type)) {
            buffer.append("package ").append(packageName).append(".service.impl;\n");
            buffer.append("\n");
            buffer.append("import lombok.extern.slf4j.Slf4j;\n");
            buffer.append("import org.springframework.beans.factory.annotation.Autowired;\n");
            buffer.append("import org.springframework.stereotype.Service;\n");
            buffer.append("import ").append(packageName).append(".dao.").append(fileName).append("Repository;\n");
            buffer.append("import ").append(packageName).append(".service.").append(fileName).append("Service;\n");
            writeOwner(buffer);
            buffer.append("@Slf4j\n");
            buffer.append("@Service\n");
            buffer.append("public class ").append(fileName).append("ServiceImpl ").append("implements ").append(fileName).append("Service {\n");
            buffer.append("    @Autowired\n");
            buffer.append("    private ").append(fileName).append("Repository ").append(lowerFirstCapse()).append("Repository;\n");

        } else if ("Repository".equals(type)) {
            buffer.append("package ").append(packageName).append(".dao;\n");
            writeOwner(buffer);
            buffer.append("public interface ").append(fileName).append("Repository").append(" {");

        } else if ("RepositoryImpl".equals(type)) {
            buffer.append("package ").append(packageName).append(".dao.impl;\n");
            buffer.append("\n");
            buffer.append("import lombok.extern.slf4j.Slf4j;\n");
            buffer.append("import org.springframework.stereotype.Repository;\n");
            buffer.append("import ").append(packageName).append(".dao.").append(fileName).append("Repository;\n");
            writeOwner(buffer);
            buffer.append("@Slf4j\n");
            buffer.append("@Repository\n");
            buffer.append("public class ").append(fileName).append("RepositoryImpl ").append("implements ").append(fileName).append("Repository {\n");

        } else if ("ServiceTest".equals(type)) {
            buffer.append("package ").append(packageName).append(".service.impl;\n");
            buffer.append("\n");
            buffer.append("import ").append(packageName).append(".component.LionConf;\n");
            buffer.append("import org.junit.After;\n");
            buffer.append("import org.junit.Before;\n");
            buffer.append("import org.junit.Test;\n");
            buffer.append("import org.mockito.InjectMocks;\n");
            buffer.append("import org.mockito.Mock;\n");
            buffer.append("import org.mockito.Mockito;\n");
            buffer.append("import org.mockito.MockitoAnnotations;\n");
            buffer.append("import static org.mockito.Matchers.*;\n");
            buffer.append("import static org.powermock.api.mockito.PowerMockito.when;\n");

            writeOwner(buffer);
            buffer.append("public class ").append(fileName).append("ServiceImplTest {\n");
            buffer.append("    @InjectMocks\n");
            buffer.append("    private ").append(fileName).append("ServiceImpl ").append(lowerFirstCapse()).append("Service;\n");
            buffer.append("    \n");
            buffer.append("    @Mock\n");
            buffer.append("    private LionConf lionConf;\n");
            buffer.append("    \n");
            buffer.append("    @Before\n");
            buffer.append("    public void setUp() throws Exception {\n");
            buffer.append("        MockitoAnnotations.initMocks(this);\n");
            buffer.append("    }\n");
            buffer.append("    \n");
            buffer.append("    @After\n");
            buffer.append("    public void tearDown() throws Exception {\n");
            buffer.append("        \n");
            buffer.append("    }\n");
            buffer.append("    \n");
            buffer.append("    @Test\n");
            buffer.append("    public void test(){\n");
            buffer.append("        \n");
            buffer.append("    }\n");
        } else if ("yml".equals(type)) {
            buffer.append("spring:\n");
            buffer.append("  application:\n");
            buffer.append("    name: ").append(projectName).append("\n");
            buffer.append("#  redis:\n");
            buffer.append("#    host: app.mark-42.com\n");
            buffer.append("#    port: 6379\n");
            buffer.append("#    password: 123456\n");
            buffer.append("#    database: 0\n");
            buffer.append("#    lettuce:\n");
            buffer.append("#      pool:\n");
            buffer.append("#        max-active: 8\n");
            buffer.append("#        max-wait: -1\n");
            buffer.append("#        max-idle: 8\n");
            buffer.append("#        min-idle: 0\n");
            buffer.append("#      shutdown-timeout: 100\n");
            buffer.append("#  cache:\n");
            buffer.append("#    redis:\n");
            buffer.append("#      time-to-live: -1\n");
            buffer.append("  datasource:\n");
            buffer.append("    type: com.alibaba.druid.pool.DruidDataSource\n");
            buffer.append("    url: jdbc:mysql://localhost:3306/jarvis?serverTimezone=UTC&useUnicode=true&characterEncoding=utf8\n");
            buffer.append("    username: root\n");
            buffer.append("    password: 12345678\n");
            buffer.append("    # 下面为连接池的补充设置，应用到上面所有数据源中\n");
            buffer.append("    druid:\n");
            buffer.append("      # 初始化大小，最小，最大\n");
            buffer.append("      initial-size: 5\n");
            buffer.append("      min-idle: 5\n");
            buffer.append("      max-active: 20\n");
            buffer.append("      # 配置获取连接等待超时的时间\n");
            buffer.append("      max-wait: 60000\n");
            buffer.append("      # 配置间隔多久才进行一次检测，检测需要关闭的空闲连接，单位是毫秒\n");
            buffer.append("      time-between-eviction-runs-millis: 60000\n");
            buffer.append("      # 配置一个连接在池中最小生存的时间，单位是毫秒\n");
            buffer.append("      min-evictable-idle-time-millis: 300000\n");
            buffer.append("      validation-query: SELECT 1 FROM DUAL\n");
            buffer.append("      test-while-idle: true\n");
            buffer.append("      test-on-borrow: false\n");
            buffer.append("      test-on-return: false\n");
            buffer.append("      # 打开PSCache，并且指定每个连接上PSCache的大小\n");
            buffer.append("      pool-prepared-statements: true\n");
            buffer.append("      # 配置监控统计拦截的filters，去掉后监控界面sql无法统计，'wall'用于防火墙\n");
            buffer.append("      max-pool-prepared-statement-per-connection-size: 20\n");
            buffer.append("      filters: stat,wall\n");
            buffer.append("      use-global-data-source-stat: true\n");
            buffer.append("      # 通过connectProperties属性来打开mergeSql功能；慢SQL记录\n");
            buffer.append("      connect-properties: druid.stat.mergeSql=true;druid.stat.slowSqlMillis=5000\n");
            buffer.append("      # 配置监控服务器\n");
            buffer.append("#      stat-view-servlet:\n");
            buffer.append("#        login-username: admin\n");
            buffer.append("#        login-password: 123456\n");
            buffer.append("#        reset-enable: false\n");
            buffer.append("#        url-pattern: /druid/*\n");
            buffer.append("        # 添加IP白名单\n");
            buffer.append("        #allow:\n");
            buffer.append("        # 添加IP黑名单，当白名单和黑名单重复时，黑名单优先级更高\n");
            buffer.append("        #deny:\n");
            buffer.append("      web-stat-filter:\n");
            buffer.append("        # 添加过滤规则\n");
            buffer.append("        url-pattern: /*\n");
            buffer.append("        # 忽略过滤格式\n");
            buffer.append("        exclusions: \"*.js,*.gif,*.jpg,*.png,*.css,*.ico,/druid/*\"\n");
            buffer.append("mybatis:\n");
            buffer.append("  #当mybatis的xml文件和mapper接口不在相同包下时\n");
            buffer.append("  #需要用mapperLocations属性指定xml文件的路径。\n");
            buffer.append("  #*是个通配符，代表所有的文件，**代表所有目录下\n");
            buffer.append("  mapper-locations: classpath:mapper/*.xml\n");
            buffer.append("  #在mapper.xml中可以使用别名而不使用类的全路径名\n");
            buffer.append("  #type-aliases-package: com.mark42.Jarvis.entity\n");
            buffer.append("logging:\n");
            buffer.append("  file:\n");
            buffer.append("    path: ./logs\n");
            buffer.append("  config: classpath:logback-spring.xml\n");
        } else if ("log".equals(type)) {
            buffer.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
            buffer.append("<configuration>\n");
            buffer.append("\n");
            buffer.append("    <contextName>").append(projectName).append("</contextName>\n");
            buffer.append("\n");
            buffer.append("    <!--各项目日志保存统一父目录->路径自己设置绝对路径和相对路径都可以-->\n");
            buffer.append("    <springProperty scope=\"context\" name=\"LOG_PATH\" source=\"logging.file.path\"/>\n");
            buffer.append("    <property name=\"LOG_PATH\" value=\"${LOG_PATH}}\"/>\n");
            buffer.append("    <property name=\"PATTERN_FORMAT\" value=\"%d{yyyy-MM-dd HH:mm:ss,SSS} [%thread] %-5level %40.40logger{40} %-4line - %msg%n\"/>\n");
            buffer.append("\n");
            buffer.append("    <!--最大保存天数-->\n");
            buffer.append("    <property name=\"KEEP_MAX_DAY\" value=\"10\"/>\n");
            buffer.append("    <!--总最大保存文件大小-->\n");
            buffer.append("    <property name=\"KEEP_TOTAL_MAX_SIZE\" value=\"1GB\"/>\n");
            buffer.append("    <!--单文件最大保存文件大小-->\n");
            buffer.append("    <property name=\"KEEP_FILE_MAX_SIZE\" value=\"10MB\"/>\n");
            buffer.append("\n");
            buffer.append("    <!--输出到控制台-->\n");
            buffer.append("    <appender name=\"console\" class=\"ch.qos.logback.core.ConsoleAppender\">\n");
            buffer.append("        <encoder>\n");
            buffer.append("            <pattern>%d{yyyy-MM-dd HH:mm:ss} [%thread] %-5level %40.40logger{40} %-4line - %msg%n</pattern>\n");
            buffer.append("        </encoder>\n");
            buffer.append("    </appender>\n");
            buffer.append("\n");
            buffer.append("    <!--输出到INFO事件记录文件-->\n");
            buffer.append("    <appender name=\"infoFile\" class=\"ch.qos.logback.core.rolling.RollingFileAppender\">\n");
            buffer.append("        <filter class=\"ch.qos.logback.classic.filter.LevelFilter\">\n");
            buffer.append("            <level>INFO</level>\n");
            buffer.append("            <onMatch>ACCEPT</onMatch>\n");
            buffer.append("            <onMismatch>DENY</onMismatch>\n");
            buffer.append("        </filter>\n");
            buffer.append("        <file>${LOG_PATH}/info/info.log</file>\n");
            buffer.append("        <rollingPolicy class=\"ch.qos.logback.core.rolling.SizeAndTimeBasedRollingPolicy\">\n");
            buffer.append("            <fileNamePattern>${LOG_PATH}/info/info-%d{yyyy-MM-dd}.%i.log.gz\n");
            buffer.append("            </fileNamePattern>\n");
            buffer.append("            <maxFileSize>${KEEP_FILE_MAX_SIZE}</maxFileSize>\n");
            buffer.append("            <maxHistory>${KEEP_MAX_DAY}</maxHistory>\n");
            buffer.append("            <totalSizeCap>${KEEP_TOTAL_MAX_SIZE}</totalSizeCap>\n");
            buffer.append("        </rollingPolicy>\n");
            buffer.append("        <encoder>\n");
            buffer.append("            <pattern>%d{yyyy-MM-dd HH:mm:ss,SSS} [%thread] %-5level %40.40logger{40} %-4line - %msg%n</pattern>\n");
            buffer.append("        </encoder>\n");
            buffer.append("    </appender>\n");
            buffer.append("\n");
            buffer.append("    <!--输出到WARN事件记录文件-->\n");
            buffer.append("    <appender name=\"warnFile\" class=\"ch.qos.logback.core.rolling.RollingFileAppender\">\n");
            buffer.append("        <filter class=\"ch.qos.logback.classic.filter.LevelFilter\">\n");
            buffer.append("            <level>WARN</level>\n");
            buffer.append("            <onMatch>ACCEPT</onMatch>\n");
            buffer.append("            <onMismatch>DENY</onMismatch>\n");
            buffer.append("        </filter>\n");
            buffer.append("        <file>${LOG_PATH}/warn/warn.log</file>\n");
            buffer.append("        <rollingPolicy class=\"ch.qos.logback.core.rolling.SizeAndTimeBasedRollingPolicy\">\n");
            buffer.append("            <fileNamePattern>${LOG_PATH}/warn/warn-%d{yyyy-MM-dd}.%i.log.gz\n");
            buffer.append("            </fileNamePattern>\n");
            buffer.append("            <maxFileSize>${KEEP_FILE_MAX_SIZE}</maxFileSize>\n");
            buffer.append("            <maxHistory>${KEEP_MAX_DAY}</maxHistory>\n");
            buffer.append("            <totalSizeCap>${KEEP_TOTAL_MAX_SIZE}</totalSizeCap>\n");
            buffer.append("        </rollingPolicy>\n");
            buffer.append("        <encoder>\n");
            buffer.append("            <pattern>%d{yyyy-MM-dd HH:mm:ss,SSS} [%thread] %-5level %40.40logger{40} %-4line - %msg%n</pattern>\n");
            buffer.append("        </encoder>\n");
            buffer.append("    </appender>\n");
            buffer.append("\n");
            buffer.append("    <!--输出到ERROR事件记录文件-->\n");
            buffer.append("    <appender name=\"errorFile\" class=\"ch.qos.logback.core.rolling.RollingFileAppender\">\n");
            buffer.append("        <filter class=\"ch.qos.logback.classic.filter.LevelFilter\">\n");
            buffer.append("            <level>ERROR</level>\n");
            buffer.append("            <onMatch>ACCEPT</onMatch>\n");
            buffer.append("            <onMismatch>DENY</onMismatch>\n");
            buffer.append("        </filter>\n");
            buffer.append("        <file>${LOG_PATH}/error/error.log</file>\n");
            buffer.append("        <rollingPolicy class=\"ch.qos.logback.core.rolling.SizeAndTimeBasedRollingPolicy\">\n");
            buffer.append("            <fileNamePattern>${LOG_PATH}/error/error-%d{yyyy-MM-dd}.%i.log.gz\n");
            buffer.append("            </fileNamePattern>\n");
            buffer.append("            <maxFileSize>${KEEP_FILE_MAX_SIZE}</maxFileSize>\n");
            buffer.append("            <maxHistory>${KEEP_MAX_DAY}</maxHistory>\n");
            buffer.append("            <totalSizeCap>${KEEP_TOTAL_MAX_SIZE}</totalSizeCap>\n");
            buffer.append("        </rollingPolicy>\n");
            buffer.append("        <encoder>\n");
            buffer.append("            <pattern>%d{yyyy-MM-dd HH:mm:ss,SSS} [%thread] %-5level %40.40logger{40} %-4line - %msg%n</pattern>\n");
            buffer.append("        </encoder>\n");
            buffer.append("    </appender>\n");
            buffer.append("\n");
            buffer.append("    <root level=\"info\">\n");
            buffer.append("        <appender-ref ref=\"console\"/>\n");
            buffer.append("        <appender-ref ref=\"infoFile\"/>\n");
            buffer.append("        <appender-ref ref=\"warnFile\"/>\n");
            buffer.append("        <appender-ref ref=\"errorFile\"/>\n");
            buffer.append("    </root>\n");
            buffer.append("</configuration>\n");
        }

        buffer.append("\n");
        buffer.append("\n");

        if (!"log".equals(type) && !"yml".equals(type)) {
            buffer.append("}");
        }


        return buffer;
    }

    private static void writeOwner(StringBuffer buffer) {
        buffer.append("\n");
        buffer.append("/**\n");
        buffer.append(" * 描述：").append(description).append("\n");
        buffer.append(" * @author ").append(author).append("\n");
        buffer.append(" */\n");
    }

    private static String lowerFirstCapse() {
        char[] chars = SpringBootFile.fileName.toCharArray();
        chars[0] += 32;
        return String.valueOf(chars);
    }

    private static boolean createPath(String path) {
        File file = new File(path);
        //如果文件夹不存在则创建
        if (!file.exists() && !file.isDirectory()) {
            return file.mkdirs();
        }
        return true;
    }


    public static class ClassBuffer {
        private final File file;
        private final StringBuffer buffer;

        ClassBuffer(File file, StringBuffer buffer) {
            this.file = file;
            this.buffer = buffer;
        }
    }


}
