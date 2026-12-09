const path = require('node:path');

module.exports = function (config) {
  config.set({
    basePath: '',
    frameworks: ['jasmine'],
    plugins: [require('karma-jasmine'), require('karma-chrome-launcher'),
      require('karma-jasmine-html-reporter'), require('karma-coverage')],
    jasmineHtmlReporter: { suppressAll: true },
    reporters: ['progress', 'kjhtml'],
    browsers: ['ChromeHeadless'],
    coverageReporter: {
      dir: path.join(__dirname, 'coverage', 'frontend'),
      subdir: '.',
      reporters: [{ type: 'html' }, { type: 'text-summary' },
        { type: 'json-summary' }, { type: 'lcovonly' }],
      check: { global: { lines: 80 } },
    },
    restartOnFileChange: true,
  });
};
