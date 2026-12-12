const jwt = require('jsonwebtoken');
const prisma = require('../lib/prisma');
const { unauthorized } = require('../lib/errors');

const COOKIE = 'token';
const MAX_AGE_MS = 7 * 24 * 60 * 60 * 1000;

function signToken(user) {
  return jwt.sign({ sub: user.id }, process.env.JWT_SECRET, { expiresIn: '7d' });
}

function setAuthCookie(res, user) {
  res.cookie(COOKIE, signToken(user), {
    httpOnly: true,
    sameSite: 'lax',
    secure: process.env.NODE_ENV === 'production' && process.env.COOKIE_SECURE === 'true',
    maxAge: MAX_AGE_MS,
  });
}

function clearAuthCookie(res) {
  res.clearCookie(COOKIE, { httpOnly: true, sameSite: 'lax' });
}

// Browsers send the httpOnly cookie; the mobile app sends "Authorization: Bearer <token>".
function readToken(req) {
  const header = req.headers.authorization;
  if (header && header.startsWith('Bearer ')) return header.slice(7).trim();
  return req.cookies && req.cookies[COOKIE];
}

// Only mobile clients get the token in the response body; web keeps it httpOnly (out of reach of XSS).
function wantsToken(req) {
  return req.get('x-client') === 'mobile';
}

async function optionalAuth(req, res, next) {
  const token = readToken(req);
  if (!token) return next();
  try {
    const { sub } = jwt.verify(token, process.env.JWT_SECRET);
    const user = await prisma.user.findUnique({
      where: { id: sub },
      select: { id: true, email: true, name: true, role: true },
    });
    if (user) req.user = user;
  } catch (_) {
  }
  next();
}

function requireAuth(req, res, next) {
  if (!req.user) return next(unauthorized());
  next();
}

module.exports = { optionalAuth, requireAuth, setAuthCookie, clearAuthCookie, signToken, wantsToken };
