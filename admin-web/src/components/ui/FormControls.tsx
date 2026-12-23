import { Search, SlidersHorizontal } from "lucide-react";
import type { InputHTMLAttributes, SelectHTMLAttributes } from "react";

type SearchFieldProps = Omit<InputHTMLAttributes<HTMLInputElement>, "type"> & {
  label: string;
};

export function SearchField({ label, className = "", ...props }: SearchFieldProps) {
  return (
    <label className="block min-w-0">
      <span className="sr-only">{label}</span>
      <span className="flex min-h-12 items-center gap-3 rounded-lg border border-border bg-white px-3 transition-colors focus-within:border-primary focus-within:ring-2 focus-within:ring-primary/20">
        <Search aria-hidden="true" className="shrink-0 text-secondary" size={18} />
        <input
          className={`min-w-0 flex-1 border-0 bg-transparent text-sm text-navy outline-none placeholder:text-secondary ${className}`}
          type="search"
          {...props}
        />
      </span>
    </label>
  );
}

type FilterControlProps = SelectHTMLAttributes<HTMLSelectElement> & {
  label: string;
  options: Array<{ label: string; value: string }>;
};

export function FilterControl({ label, options, className = "", ...props }: FilterControlProps) {
  return (
    <label className="relative block min-w-0">
      <span className="sr-only">{label}</span>
      <span className="flex min-h-12 items-center gap-2 rounded-lg border border-border bg-white px-3 transition-colors focus-within:border-primary focus-within:ring-2 focus-within:ring-primary/20">
        <SlidersHorizontal aria-hidden="true" className="shrink-0 text-secondary" size={16} />
        <select
          className={`min-w-0 flex-1 appearance-none bg-transparent pr-1 text-sm text-navy outline-none ${className}`}
          {...props}
        >
          <option value="">{label}</option>
          {options.map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </select>
      </span>
    </label>
  );
}

type TextFieldProps = InputHTMLAttributes<HTMLInputElement> & {
  label: string;
  error?: string;
};

export function TextField({ label, error, id, className = "", ...props }: TextFieldProps) {
  const fieldId = id ?? props.name ?? label.toLowerCase().replaceAll(" ", "-");
  const errorId = `${fieldId}-error`;
  return (
    <label className="block space-y-2" htmlFor={fieldId}>
      <span className="text-sm font-medium text-navy">{label}</span>
      <input
        className={`min-h-12 w-full rounded-lg border border-border bg-white px-3 text-sm text-navy outline-none placeholder:text-secondary transition-colors focus:border-primary focus:ring-2 focus:ring-primary/20 ${error ? "border-error" : ""} ${className}`}
        id={fieldId}
        aria-describedby={error ? errorId : undefined}
        aria-invalid={Boolean(error)}
        {...props}
      />
      {error && (
        <span className="block text-sm text-error" id={errorId}>
          {error}
        </span>
      )}
    </label>
  );
}
