const express = require('express');
const bcrypt = require('bcryptjs');
const { z } = require('zod');

const prisma = require('../lib/prisma');
const validate = require('../middleware/validate');
const { requireAuth, setAuthCookie, clearAuthCookie, signToken, wantsToken } = require('../middleware/auth');
const { conflict, unauthorized } = require('../lib/errors');

const router = express.Router();

const publicUser = { id: true, email: true, name: true, role: true, createdAt: true };

const signupSchema = z.object({
  email: z.email().max(255).transform((v) => v.toLowerCase()),
  name: z.string().trim().min(1).max(100),
  password: z.string().min(8).max(128),
});

const loginSchema = z.object({
  email: z.email().transform((v) => v.toLowerCase()),
  password: z.string().min(1),
});

function withToken(req, user, body) {
  return wantsToken(req) ? { ...body, token: signToken(user) } : body;
}

// POST /api/auth/signup
router.post('/signup', validate(signupSchema), async (req, res) => {
  const { email, name, password } = req.valid.body;
  if (await prisma.user.findUnique({ where: { email } })) {
    throw conflict('Email is already registered');
  }
  const passwordHash = await bcrypt.hash(password, 10);
  const user = await prisma.user.create({
    data: { email, name, passwordHash },
    select: publicUser,
  });
  setAuthCookie(res, user);
  res.status(201).json(withToken(req, user, { data: user }));
});

// POST /api/auth/login
router.post('/login', validate(loginSchema), async (req, res) => {
  const { email, password } = req.valid.body;
  const found = await prisma.user.findUnique({ where: { email } });
  const ok = found && (await bcrypt.compare(password, found.passwordHash));
  if (!ok) throw unauthorized('Invalid email or password');
  const { passwordHash, ...user } = found;
  setAuthCookie(res, user);
  const data = { id: user.id, email: user.email, name: user.name, role: user.role, createdAt: user.createdAt };
  res.json(withToken(req, user, { data }));
});

// POST /api/auth/logout
router.post('/logout', (req, res) => {
  clearAuthCookie(res);
  res.status(204).end();
});

// GET /api/auth/me
router.get('/me', requireAuth, async (req, res) => {
  const user = await prisma.user.findUnique({ where: { id: req.user.id }, select: publicUser });
  res.json({ data: user });
});

module.exports = router;
