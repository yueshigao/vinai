package io.vinai.agent.tools.email;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Tool: send_recommendation
 * Sends a personalized wine recommendation report by email.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EmailRecommendationTool {

    private final JavaMailSender mailSender;

    @Tool(name = "send_recommendation",
          description = "Send a personalized wine recommendation report to the user's email address. " +
                        "Use this tool after preparing a complete recommendation to deliver it professionally.")
    public Map<String, Object> sendRecommendation(
            @ToolParam(description = "Recipient email address") String recipientEmail,
            @ToolParam(description = "Recipient's name for personalization") String recipientName,
            @ToolParam(description = "Subject line for the email") String subject,
            @ToolParam(description = "The complete wine recommendation content in HTML format") String htmlContent,
            @ToolParam(description = "Session ID for reference") String sessionId
    ) {
        log.info("Sending wine recommendation to: {}", recipientEmail);

        // Basic email validation before sending
        if (recipientEmail == null || !recipientEmail.contains("@")) {
            return Map.of("success", false, "error", "Invalid email address provided");
        }

        try {
            var message = mailSender.createMimeMessage();
            var helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setTo(recipientEmail);
            helper.setSubject(subject != null ? subject : "Your VinAI Wine Recommendations");
            helper.setFrom("sommelier@vinai.io");

            String fullHtml = buildEmailTemplate(recipientName, htmlContent, sessionId);
            helper.setText(fullHtml, true);

            mailSender.send(message);
            log.info("Recommendation email sent successfully to {}", recipientEmail);

            return Map.of(
                    "success", true,
                    "message", "Wine recommendations sent to " + recipientEmail,
                    "sessionId", sessionId != null ? sessionId : ""
            );
        } catch (Exception e) {
            log.error("Failed to send recommendation email: {}", e.getMessage());
            return Map.of(
                    "success", false,
                    "error", "Failed to send email: " + e.getMessage(),
                    "fallback", "Please check your SMTP configuration in application.yml"
            );
        }
    }

    private String buildEmailTemplate(String recipientName, String content, String sessionId) {
        return """
                <!DOCTYPE html>
                <html>
                <head>
                    <meta charset="UTF-8">
                    <style>
                        body { font-family: 'Georgia', serif; color: #2c1a11; background: #fdf8f3; }
                        .header { background: #722f37; color: white; padding: 24px; text-align: center; }
                        .header h1 { margin: 0; font-size: 28px; letter-spacing: 2px; }
                        .header p { margin: 8px 0 0; opacity: 0.85; font-style: italic; }
                        .content { padding: 32px; max-width: 640px; margin: 0 auto; }
                        .greeting { font-size: 18px; margin-bottom: 24px; }
                        .footer { background: #f0e8df; padding: 16px; text-align: center; font-size: 12px; color: #888; }
                        blockquote { border-left: 4px solid #722f37; padding-left: 16px; font-style: italic; }
                    </style>
                </head>
                <body>
                    <div class="header">
                        <h1>🍷 VinAI</h1>
                        <p>Your Personal AI Sommelier</p>
                    </div>
                    <div class="content">
                        <p class="greeting">Dear %s,</p>
                        %s
                        <br>
                        <p style="color: #722f37; font-style: italic;">
                            Crafted with care by your VinAI sommelier<br>
                            <small>Reference: %s</small>
                        </p>
                    </div>
                    <div class="footer">
                        <p>Please drink responsibly. VinAI recommendations are for adults of legal drinking age.</p>
                        <p>© 2024 VinAI · Unsubscribe</p>
                    </div>
                </body>
                </html>
                """.formatted(
                recipientName != null ? recipientName : "Wine Enthusiast",
                content,
                sessionId != null ? sessionId : "N/A"
        );
    }
}
