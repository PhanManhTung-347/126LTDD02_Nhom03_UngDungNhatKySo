using Microsoft.EntityFrameworkCore;
using NhatKySo.Api;

var builder = WebApplication.CreateBuilder(args);
builder.Services.AddDbContext<NhatKySoContext>(options =>
    options.UseSqlServer(builder.Configuration.GetConnectionString("NhatKySo")));
builder.Services.AddControllers();
var app = builder.Build();
app.MapControllers();
app.Run();
