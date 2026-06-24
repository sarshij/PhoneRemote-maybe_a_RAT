const crypto = require("crypto");
const config = require("./config");

function generateToken() {
  return crypto.randomBytes(config.tokenLength).toString("hex");
}

function hashToken(token) {
  return crypto.createHash("sha256").update(token).digest("hex");
}

function validateToken(token, storedHash) {
  const inputHash = hashToken(token);
  return crypto.timingSafeEqual(Buffer.from(inputHash), Buffer.from(storedHash));
}

module.exports = { generateToken, hashToken, validateToken };
