
import { useEffect, useState } from 'react';

export default function useAuth() {
  const [authed, setAuthed] = useState(false);
  useEffect(() => {
    const url = new URL(window.location.href);
    if (url.searchParams.get('authed') === 'true') {
      setAuthed(true);
      url.searchParams.delete('authed');
      window.history.replaceState({}, '', url.pathname + url.search);
    }
  }, []);
  return authed;
}
