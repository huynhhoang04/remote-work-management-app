const fs = require('fs');
const path = require('path');

/** Cấu hình Firebase Android tùy chọn, giữ build no-op khi chưa có client config.
 * File service-account chứa private_key chỉ dùng backend, không đưa vào mobile. */
module.exports = ({ config }) => {
  const clientConfig = path.join(__dirname, 'google-services.json');
  return {
    ...config,
    android: {
      ...config.android,
      ...(fs.existsSync(clientConfig) ? { googleServicesFile: './google-services.json' } : {}),
    },
  };
};
