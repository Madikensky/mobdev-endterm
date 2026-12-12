const express = require('express');

const router = express.Router();

router.use('/auth', require('./auth'));
router.use('/users', require('./users'));
router.use('/sites', require('./sites'));
router.use('/issues', require('./issues'));

module.exports = router;
