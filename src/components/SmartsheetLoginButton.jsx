
import React from 'react';

export default function SmartsheetLoginButton() {
  const startLogin = () => {
    window.location.href = `${import.meta.env.VITE_API_BASE || 'http://localhost:8080'}/auth/login`;
  };
  return (
    <button className="button" onClick={startLogin} style={{ padding: '8px 12px', borderRadius: 10 }}>
      Sign in with Smartsheet
    </button>
  );
}
