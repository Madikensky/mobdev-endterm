const express = require('express');
const { z } = require('zod');

const prisma = require('../lib/prisma');
const validate = require('../middleware/validate');
const { requireAuth } = require('../middleware/auth');
const { listQuery, pageMeta } = require('../lib/query');
const { notFound, forbidden } = require('../lib/errors');
const { SEVERITIES, ISSUE_STATUSES, issueInclude } = require('../lib/issues');

const router = express.Router();

const idParams = z.object({ id: z.coerce.number().int().positive() });

const updateSchema = z
  .object({
    title: z.string().trim().min(1).max(255),
    description: z.string().trim().max(5000).nullable(),
    severity: z.enum(SEVERITIES),
    status: z.enum(ISSUE_STATUSES),
  })
  .partial()
  .refine((v) => Object.keys(v).length > 0, { message: 'Provide at least one field to update' });

const listSchema = listQuery(['createdAt', 'severity', 'status', 'title'], {
  status: z.enum(ISSUE_STATUSES).optional(),
  severity: z.enum(SEVERITIES).optional(),
  scope: z.enum(['reported', 'mysites']).default('reported'),
});

// Author, owner of the site, or admin may change an issue.
const canManage = (user, issue) =>
  user.role === 'ADMIN' || issue.authorId === user.id || issue.site.ownerId === user.id;

async function loadIssue(id) {
  const issue = await prisma.issue.findUnique({ where: { id }, include: issueInclude });
  if (!issue) throw notFound('Issue not found');
  return issue;
}

// GET /api/issues - my issues: ?scope=reported (I wrote them) | mysites (on sites I own)
router.get('/', requireAuth, validate(listSchema, 'query'), async (req, res) => {
  const { page, limit, sort, order, search, status, severity, scope } = req.valid.query;
  const where = scope === 'mysites' ? { site: { ownerId: req.user.id } } : { authorId: req.user.id };
  if (status) where.status = status;
  if (severity) where.severity = severity;
  if (search) {
    where.OR = [
      { title: { contains: search, mode: 'insensitive' } },
      { description: { contains: search, mode: 'insensitive' } },
    ];
  }
  const [total, data] = await Promise.all([
    prisma.issue.count({ where }),
    prisma.issue.findMany({
      where,
      include: issueInclude,
      orderBy: { [sort]: order },
      skip: (page - 1) * limit,
      take: limit,
    }),
  ]);
  res.json({ data, meta: pageMeta(page, limit, total) });
});

// GET /api/issues/:id - public
router.get('/:id', validate(idParams, 'params'), async (req, res) => {
  res.json({ data: await loadIssue(req.valid.params.id) });
});

// PUT /api/issues/:id
router.put('/:id', requireAuth, validate(idParams, 'params'), validate(updateSchema), async (req, res) => {
  const existing = await loadIssue(req.valid.params.id);
  if (!canManage(req.user, existing)) throw forbidden('You cannot edit this issue');
  const issue = await prisma.issue.update({
    where: { id: existing.id },
    data: req.valid.body,
    include: issueInclude,
  });
  res.json({ data: issue });
});

// DELETE /api/issues/:id
router.delete('/:id', requireAuth, validate(idParams, 'params'), async (req, res) => {
  const existing = await loadIssue(req.valid.params.id);
  if (!canManage(req.user, existing)) throw forbidden('You cannot delete this issue');
  await prisma.issue.delete({ where: { id: existing.id } });
  res.status(204).end();
});

module.exports = router;
