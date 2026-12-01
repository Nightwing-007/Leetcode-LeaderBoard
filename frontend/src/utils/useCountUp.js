import { useState, useEffect, useRef } from 'react';

/**
 * Animated count-up hook. Counts from 0 to `end` over `duration` ms.
 * Uses requestAnimationFrame for smooth 60fps animation.
 */
export function useCountUp(end, duration = 800, decimals = 0) {
  const [value, setValue] = useState(0);
  const prevEnd = useRef(0);
  const frameRef = useRef(null);

  useEffect(() => {
    const numEnd = Number(end);
    if (end === null || end === undefined || isNaN(numEnd)) {
      setValue(0);
      return;
    }

    const startVal = prevEnd.current;
    const startTime = performance.now();
    const diff = numEnd - startVal;
    const factor = Math.pow(10, Math.max(0, decimals));

    if (diff === 0) {
      setValue(numEnd);
      return;
    }

    const animate = (currentTime) => {
      const elapsed = currentTime - startTime;
      const progress = Math.min(elapsed / duration, 1);
      // Ease out quad for smooth deceleration
      const eased = 1 - (1 - progress) * (1 - progress);
      if (progress < 1) {
        const current = Math.round((startVal + diff * eased) * factor) / factor;
        setValue(current);
        frameRef.current = requestAnimationFrame(animate);
      } else {
        setValue(numEnd);
        prevEnd.current = numEnd;
      }
    };

    frameRef.current = requestAnimationFrame(animate);

    return () => {
      if (frameRef.current) {
        cancelAnimationFrame(frameRef.current);
      }
    };
  }, [end, duration, decimals]);

  return value;
}
