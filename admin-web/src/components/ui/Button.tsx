import type { ButtonHTMLAttributes } from "react";

type ButtonProps = ButtonHTMLAttributes<HTMLButtonElement> & {
  variant?: "primary" | "secondary" | "ghost" | "danger";
  size?: "default" | "small";
};

const variants: Record<NonNullable<ButtonProps["variant"]>, string> = {
  primary: "bg-primary text-white hover:bg-primary-dark focus-visible:ring-primary",
  secondary:
    "border border-border bg-white text-navy hover:bg-slate-50 focus-visible:ring-primary",
  ghost: "text-secondary hover:bg-slate-100 focus-visible:ring-primary",
  danger: "bg-error text-white hover:bg-red-700 focus-visible:ring-error",
};

export default function Button({
  variant = "primary",
  size = "default",
  className = "",
  type = "button",
  ...props
}: ButtonProps) {
  const sizeClasses =
    size === "small" ? "min-h-10 px-3 text-sm" : "min-h-12 px-4 text-sm";

  return (
    <button
      className={`inline-flex items-center justify-center gap-2 rounded-lg font-semibold transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-offset-2 disabled:cursor-not-allowed disabled:opacity-50 ${variants[variant]} ${sizeClasses} ${className}`}
      type={type}
      {...props}
    />
  );
}
