import { useEffect, useState } from 'react';

const QUERY = '(max-width: 599.98px)';

/** True en ancho compacto (< 600 px). Sin `matchMedia` (jsdom) devuelve false. */
export function useIsCompact(): boolean {
  const [compact, setCompact] = useState(() => window.matchMedia?.(QUERY).matches ?? false);
  useEffect(() => {
    const mq = window.matchMedia?.(QUERY);
    if (!mq) return;
    const update = () => setCompact(mq.matches);
    update();
    mq.addEventListener('change', update);
    return () => mq.removeEventListener('change', update);
  }, []);
  return compact;
}
