const path = require("path");

module.exports = {
  port: parseInt(process.env.PORT, 10) || 3000,
  dbPath: process.env.DB_PATH || path.join(__dirname, "..", "data", "phone-remote.db"),
  heartbeatTimeoutMs: 90000,
  heartbeatIntervalMs: 30000,
  maxMessageRate: 100,
  tokenLength: 32,
  frontendDir: path.join(__dirname, "frontend"),
};
