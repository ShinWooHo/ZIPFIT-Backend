package com.example.zipfit.service.notification; // 추천 알림 관련 코드를 같은 폴더에 모아요.

import org.slf4j.Logger; // 발송 실패를 서버 콘솔에 기록할 때 써요.
import org.slf4j.LoggerFactory; // 이 파일에서 쓸 로그 도구를 만들어요.
import org.springframework.beans.factory.annotation.Value; // 설정 파일에서 발신 주소를 읽어요.
import org.springframework.context.annotation.Profile; // 메일 기능을 켰을 때만 발송기를 준비해요.
import org.springframework.mail.MailException; // 메일 발송 중에 생기는 오류를 잡아요.
import jakarta.mail.MessagingException;
import java.nio.charset.StandardCharsets;
import org.springframework.mail.javamail.JavaMailSender; // SMTP 서버에 이메일을 맡기는 도구예요.
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component; // Spring이 이 발송기를 만들어 주게 해요.

@Component // 다른 코드가 이 발송기를 받아서 쓸 수 있게 등록해요.
@Profile("dev | mail") // 기본 개발 환경이나 메일 프로필을 켠 환경에서 발송기를 준비해요.
public class SmtpRecommendationEmailSender { // 추천 서비스가 요청하면 실제 메일을 보내요.
    private static final Logger log = LoggerFactory.getLogger(SmtpRecommendationEmailSender.class); // 실패 원인의 종류를 기록해요.
    private final JavaMailSender mailSender; // 네이버 SMTP에 연결할 도구를 기억해요.
    private final boolean configured;
    private final String from; // ZIPFIT 발신용 이메일 주소를 기억해요.

    public SmtpRecommendationEmailSender(
            @Value("${zipfit.recommendation.smtp.host:smtp.naver.com}") String host,
            @Value("${zipfit.recommendation.smtp.port:465}") int port,
            @Value("${zipfit.recommendation.smtp.username:}") String from,
            @Value("${zipfit.recommendation.smtp.password:}") String password
    ) {
        var sender = new JavaMailSenderImpl();
        sender.setHost(host);
        sender.setPort(port);
        sender.setUsername(from);
        sender.setPassword(password);
        sender.setDefaultEncoding(StandardCharsets.UTF_8.name());
        var properties = sender.getJavaMailProperties();
        properties.setProperty("mail.smtp.auth", "true");
        properties.setProperty("mail.smtp.ssl.enable", "true");
        properties.setProperty("mail.smtp.connectiontimeout", "5000");
        properties.setProperty("mail.smtp.timeout", "5000");
        properties.setProperty("mail.smtp.writetimeout", "5000");

        this.mailSender = sender;
        this.configured = !from.isBlank() && !password.isBlank();
        this.from = from;
    }

    public boolean isConfigured() {
        return configured;
    }

    public boolean sendMessage(String email, String subject, String plainText, String html) {
        try { // SMTP가 메일을 받았는지 확인해요.
            var letter = mailSender.createMimeMessage();
            var message = new MimeMessageHelper(letter, MimeMessageHelper.MULTIPART_MODE_RELATED,
                    StandardCharsets.UTF_8.name());
            message.setFrom(from);
            message.setTo(email);
            message.setSubject(subject);
            message.setText(plainText, html);
            mailSender.send(letter); // 이 줄에서 네이버 SMTP에 실제 메일을 보내요.
            return true; // SMTP가 메일을 받아들였다고 호출한 쪽에 알려줘요.
        } catch (MailException | MessagingException exception) {
            log.warn("추천 이메일 발송 실패 ({})", exception.getClass().getSimpleName()); // 이메일 주소와 비밀번호를 빼고 오류 종류만 남겨요.
            return false; // 실패를 알려서 호출한 쪽에서 다시 시도할 수 있게 해요.
        } // 메일을 보낸 결과 확인을 마쳐요.
    } // 이메일 한 통의 발송 처리가 끝났어요.
} // SMTP 발송기 파일을 마쳐요.
