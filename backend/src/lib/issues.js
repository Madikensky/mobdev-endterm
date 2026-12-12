const SEVERITIES = ['LOW', 'MEDIUM', 'HIGH'];
const ISSUE_STATUSES = ['OPEN', 'IN_PROGRESS', 'RESOLVED'];

const issueInclude = {
  author: { select: { id: true, name: true } },
  site: { select: { id: true, name: true, ownerId: true } },
};

module.exports = { SEVERITIES, ISSUE_STATUSES, issueInclude };
