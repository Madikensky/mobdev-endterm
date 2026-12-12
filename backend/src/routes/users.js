const express = require('express');
const bcrypt = require('bcryptjs');
const { z } = require('zod');

const prisma = require('../lib/prisma');
const validate = require('../middleware/validate');
const { requireAuth } = require('../middleware/auth');
const { unauthorized } = require('../lib/errors');

const router = express.Router();

const updateSchema = z
  .object({
    name: z.string().trim().min(1).max(100).optional(),
    currentPassword: z.string().optional(),
    newPassword: z.string().min(8).max(128).optional(),
  })
  .refine((v) => v.name !== undefined || v.newPassword !== undefined, {
    message: 'Provide name and/or newPassword',
  })
  .refine((v) => v.newPassword === undefined || v.currentPassword, {
    message: 'currentPassword is required to set a new password',
    path: ['currentPassword'],
  });

// PATCH /api/users/me - update own profile / password
router.patch('/me', requireAuth, validate(updateSchema), async (req, res) => {
  const { name, currentPassword, newPassword } = req.valid.body;
  const data = {};
  if (name !== undefined) data.name = name;
  if (newPassword !== undefined) {
    const me = await prisma.user.findUnique({ where: { id: req.user.id } });
    if (!(await bcrypt.compare(currentPassword, me.passwordHash))) {
      throw unauthorized('Current password is incorrect');
    }
    data.passwordHash = await bcrypt.hash(newPassword, 10);
  }
  const user = await prisma.user.update({
    where: { id: req.user.id },
    data,
    select: { id: true, email: true, name: true, role: true, createdAt: true },
  });
  res.json({ data: user });
});

// DELETE /api/users/me - delete own account (cascades to own sites and issues)
router.delete('/me', requireAuth, async (req, res) => {
  await prisma.user.delete({ where: { id: req.user.id } });
  res.clearCookie('token');
  res.status(204).end();
});

module.exports = router;
