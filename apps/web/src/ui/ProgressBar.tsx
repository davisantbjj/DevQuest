type ProgressBarProps = { label: string; value: number; max: number; text: string };

/** text diz o mesmo que a barra, para quem não a vê. */
export function ProgressBar({ label, value, max, text }: ProgressBarProps) {
  return (
    <span
      role="progressbar"
      aria-label={label}
      aria-valuemin={0}
      aria-valuemax={max}
      aria-valuenow={value}
      aria-valuetext={text}
      className="block h-4 min-w-0 flex-1 overflow-hidden rounded-full border-2 border-primary-edge bg-page"
    >
      <span
        className="block h-full rounded-full bg-primary transition-[width] duration-500 ease-out motion-reduce:transition-none"
        style={{ width: `${max === 0 ? 0 : (value / max) * 100}%` }}
      />
    </span>
  );
}
