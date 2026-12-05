using System.Security.Claims;
using System.Text;
using System.Threading.RateLimiting;
using Microsoft.AspNetCore.Authentication.JwtBearer;
using Microsoft.AspNetCore.Identity;
using Microsoft.AspNetCore.RateLimiting;
using Microsoft.EntityFrameworkCore;
using Microsoft.IdentityModel.Tokens;
using Microsoft.OpenApi.Models;
using NhatKySo.Api;

var builder = WebApplication.CreateBuilder(args);
var connection = builder.Configuration.GetConnectionString("NhatKySo")
    ?? throw new InvalidOperationException("Thiếu ConnectionStrings:NhatKySo.");
var auth = AuthOptions.Load(builder.Configuration);

builder.Services.AddDbContext<NhatKySoContext>(options => options.UseSqlServer(connection));
builder.Services.AddHttpContextAccessor();
builder.Services.AddScoped<Store>();
builder.Services.AddScoped<Accounts>();
builder.Services.AddSingleton(auth);
builder.Services.AddSingleton<IPasswordHasher<Account>, PasswordHasher<Account>>();
builder.Services.AddSingleton<VerificationMail>();
builder.Services.AddHttpClient<AiClient>(http =>
{
    http.BaseAddress = new Uri("https://generativelanguage.googleapis.com/");
    http.Timeout = TimeSpan.FromSeconds(20);
});
builder.Services.AddAuthentication(JwtBearerDefaults.AuthenticationScheme).AddJwtBearer(options =>
{
    options.MapInboundClaims = false;
    options.TokenValidationParameters = new TokenValidationParameters
    {
        ValidIssuer = auth.Issuer,
        ValidAudience = auth.Audience,
        ValidateIssuer = true,
        ValidateAudience = true,
        ValidateLifetime = true,
        ValidateIssuerSigningKey = true,
        IssuerSigningKey = new SymmetricSecurityKey(auth.Key),
        ValidAlgorithms = [SecurityAlgorithms.HmacSha256],
        NameClaimType = "sub",
        RoleClaimType = "role",
        ClockSkew = TimeSpan.FromSeconds(15)
    };
    options.Events = new JwtBearerEvents
    {
        OnTokenValidated = async context =>
        {
            var principal = context.Principal!;
            var token = context.HttpContext.RequestAborted;
            if (!Guid.TryParse(principal.FindFirstValue("sub"), out var id) ||
                !Guid.TryParse(principal.FindFirstValue("sid"), out var sid))
            {
                context.Fail("Token thiếu thông tin phiên.");
                return;
            }
            var db = context.HttpContext.RequestServices.GetRequiredService<NhatKySoContext>();
            var role = principal.FindFirstValue("role");
            var now = DateTimeOffset.UtcNow;
            var active = await (from s in db.Set<DeviceSession>().AsNoTracking()
                                join u in db.Set<Account>().AsNoTracking() on s.AccountId equals u.Id
                                where s.Id == sid && s.AccountId == id && s.RevokedAt == null
                                      && s.ExpiresAt > now && u.Verified && !u.Locked && u.Role == role
                                select s.Id).AnyAsync(token);
            if (!active) context.Fail("Phiên đã hết hạn hoặc bị thu hồi.");
        }
    };
});
builder.Services.AddAuthorization();
builder.Services.AddRateLimiter(options =>
{
    options.RejectionStatusCode = 429;
    options.AddPolicy("auth", ctx => RateLimitPartition.GetFixedWindowLimiter(
        ctx.Connection.RemoteIpAddress?.ToString() ?? "unknown", _ => new FixedWindowRateLimiterOptions
        { PermitLimit = 25, Window = TimeSpan.FromMinutes(5), QueueLimit = 0 }));
    options.AddPolicy("ai", ctx => RateLimitPartition.GetFixedWindowLimiter(
        ctx.User.FindFirstValue("sub") ?? "anonymous", _ => new FixedWindowRateLimiterOptions
        { PermitLimit = 6, Window = TimeSpan.FromMinutes(1), QueueLimit = 0 }));
});
builder.Services.AddControllers(options => options.SuppressImplicitRequiredAttributeForNonNullableReferenceTypes = true);
builder.Services.AddEndpointsApiExplorer();
builder.Services.AddSwaggerGen(options =>
{
    options.AddSecurityDefinition("Bearer", new OpenApiSecurityScheme
    {
        Name = "Authorization",
        Type = SecuritySchemeType.Http,
        Scheme = "bearer",
        BearerFormat = "JWT",
        In = ParameterLocation.Header
    });
    options.AddSecurityRequirement(new OpenApiSecurityRequirement
    {
        [new OpenApiSecurityScheme
        {
            Reference = new OpenApiReference
            { Type = ReferenceType.SecurityScheme, Id = "Bearer" }
        }] = Array.Empty<string>()
    });
});
builder.WebHost.ConfigureKestrel(options => options.Limits.MaxRequestBodySize = 6 * 1024 * 1024);
var app = builder.Build();
app.Use(async (ctx, next) =>
{
    try { await next(); }
    catch (ApiError e) when (!ctx.Response.HasStarted)
    {
        await Results.Problem(statusCode: e.Status, title: e.Code, detail: e.Message,
            extensions: e.Info).ExecuteAsync(ctx);
    }
    catch (Microsoft.Data.SqlClient.SqlException e) when (!ctx.Response.HasStarted && e.Number == 51001)
    {
        await Results.Problem(statusCode: 503, title: "write_busy", detail: "Máy chủ đang bận. Hãy gửi lại cùng operationId.")
            .ExecuteAsync(ctx);
    }
    catch (DbUpdateException e) when (!ctx.Response.HasStarted &&
        e.InnerException is Microsoft.Data.SqlClient.SqlException { Number: 2601 or 2627 })
    {
        await Results.Problem(statusCode: 409, title: "duplicate", detail: "Bản ghi đã tồn tại.")
            .ExecuteAsync(ctx);
    }
});
if (app.Environment.IsDevelopment()) { app.UseSwagger(); app.UseSwaggerUI(); }
else { app.UseHsts(); app.UseHttpsRedirection(); }
app.UseAuthentication();
app.UseRateLimiter();
app.UseAuthorization();

app.MapControllers();
if (args.Contains("--seed-admin", StringComparer.Ordinal))
{
    await using var scope = app.Services.CreateAsyncScope();
    await scope.ServiceProvider.GetRequiredService<Accounts>().SeedAdmin(CancellationToken.None);
    return;
}
await app.RunAsync();