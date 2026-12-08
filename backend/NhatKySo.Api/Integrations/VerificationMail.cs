using System.Globalization;
using System.IdentityModel.Tokens.Jwt;
using System.Net;
using System.Net.Mail;
using System.Security.Claims;
using System.Security.Cryptography;
using System.Text;
using Google.Apis.Auth;
using Microsoft.AspNetCore.Identity;
using Microsoft.EntityFrameworkCore;
using Microsoft.IdentityModel.Tokens;

namespace NhatKySo.Api;

public sealed class VerificationMail(
    IConfiguration cfg, IHostEnvironment env, ILogger<VerificationMail> logger)
{
    public async Task Send(string email, string purpose, string code, CancellationToken ct)
    {
        if (env.IsDevelopment() && cfg.GetValue<bool>("Auth:DemoOtp"))
        {
            logger.LogWarning("OTP DEMO {Purpose} cho {Email}: {Code}", purpose, email, code);
            return;
        }

        var host = cfg["Smtp:Host"];
        var sender = cfg["Smtp:From"];

        if (string.IsNullOrWhiteSpace(host) || string.IsNullOrWhiteSpace(sender))
            throw new ApiError(503, "mail_unavailable", "Dịch vụ gửi mã chưa được cấu hình.");

        using var message = new MailMessage(
            sender, email, "Mã xác thực Nhật Ký Số",
            $"Mã cho yêu cầu {purpose}: {code}. Mã hết hạn sau 10 phút.");

        using var mail = new SmtpClient(host, cfg.GetValue("Smtp:Port", 587))
        {
            EnableSsl = true
        };

        if (cfg["Smtp:Username"] is { Length: > 0 } username)
            mail.Credentials = new NetworkCredential(username, cfg["Smtp:Password"]);

        try
        {
            await mail.SendMailAsync(message, ct);
        }
        catch (SmtpException)
        {
            throw new ApiError(503, "mail_unavailable", "Chưa gửi được mã. Hãy thử lại.");
        }
    }

    public async Task SendGoogleWelcome(string email, string? displayName)
    {
        var host = cfg["Smtp:Host"];
        var sender = cfg["Smtp:From"];

        if (string.IsNullOrWhiteSpace(host) || string.IsNullOrWhiteSpace(sender))
        {
            logger.LogWarning("Bỏ qua email chào mừng vì SMTP chưa được cấu hình.");
            return;
        }

        var name = string.IsNullOrWhiteSpace(displayName) ? "bạn" : displayName.Trim();
        var safeName = WebUtility.HtmlEncode(name);

        var html = $$"""
        <!doctype html>
        <html lang="vi">
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width, initial-scale=1">
        </head>
        <body style="margin:0;padding:0;background:#f1f5f8;font-family:Arial,sans-serif;color:#20334d;">
          <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0">
            <tr>
              <td align="center" style="padding:36px 16px;">
                <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0"
                       style="max-width:560px;background:#ffffff;border:1px solid #dce5ed;border-radius:20px;">
                  <tr>
                    <td style="padding:32px;background:#1d3559;color:#ffffff;border-radius:19px 19px 0 0;">
                      <p style="margin:0 0 12px;font-size:14px;font-weight:bold;color:#afe1d8;">
                        Nhật Ký Số
                      </p>
                      <h1 style="margin:0;font-size:29px;line-height:1.25;">
                        Chào mừng bạn đến với<br>Nhật Ký Số!
                      </h1>
                    </td>
                  </tr>
                  <tr>
                    <td style="padding:30px;font-size:16px;line-height:1.65;">
                      <p style="margin:0 0 12px;">Chào <strong>{{safeName}}</strong>,</p>
                      <p style="margin:0 0 22px;">
                        Tài khoản Nhật Ký Số của bạn đã được tạo bằng Google.
                        Từ hôm nay, bạn có thể ghi lại những chuyện nhỏ trong ngày
                        và lưu những khoảnh khắc muốn xem lại.
                      </p>
                      <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0">
                        <tr>
                          <td style="padding:18px;background:#edf7f5;border-radius:12px;">
                            <strong style="color:#205c54;">Bắt đầu với một trang nhật ký</strong><br>
                            Mở ứng dụng, vào mục Nhật ký và viết vài dòng về điều
                            bạn muốn nhớ hôm nay.
                          </td>
                        </tr>
                      </table>
                      <p style="margin:24px 0 0;">
                        Hẹn gặp bạn trong ứng dụng,<br>
                        <strong>Nhóm Nhật Ký Số</strong>
                      </p>
                    </td>
                  </tr>
                  <tr>
                    <td style="padding:18px 30px;border-top:1px solid #e7edf3;color:#52647a;font-size:13px;line-height:1.5;">
                      Bạn nhận được email này vì tài khoản vừa được tạo bằng Google trên Nhật Ký Số.
                    </td>
                  </tr>
                </table>
              </td>
            </tr>
          </table>
        </body>
        </html>
        """;

        var plainText =
            $"Chào {name},\n\n" +
            "Tài khoản Nhật Ký Số của bạn đã được tạo bằng Google.\n" +
            "Mở ứng dụng, vào mục Nhật ký và viết vài dòng về điều bạn muốn nhớ hôm nay.\n\n" +
            "Hẹn gặp bạn trong ứng dụng,\nNhóm Nhật Ký Số";

        try
        {
            using var message = new MailMessage
            {
                From = new MailAddress(sender, "Nhật Ký Số", Encoding.UTF8),
                Subject = "Chào mừng bạn đến với Nhật Ký Số!",
                SubjectEncoding = Encoding.UTF8,
                Body = plainText,
                BodyEncoding = Encoding.UTF8
            };
            message.To.Add(email);
            message.AlternateViews.Add(
                AlternateView.CreateAlternateViewFromString(html, Encoding.UTF8, "text/html"));

            using var smtp = new SmtpClient(host, cfg.GetValue("Smtp:Port", 587))
            {
                EnableSsl = true
            };

            if (cfg["Smtp:Username"] is { Length: > 0 } username)
                smtp.Credentials = new NetworkCredential(username, cfg["Smtp:Password"]);

            using var timeout = new CancellationTokenSource(TimeSpan.FromSeconds(5));
            await smtp.SendMailAsync(message, timeout.Token);
        }
        catch (Exception ex) when (
            ex is SmtpException or OperationCanceledException
                or FormatException or ArgumentException or InvalidOperationException)
        {
            logger.LogWarning(
                "Gửi email chào mừng Google thất bại ({ErrorType}).", ex.GetType().Name);
        }
    }
}
