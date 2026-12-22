export type UserRole = "student" | "admin" | "staff";

export interface User {
  uid: string;
  name: string;
  email: string;
  phone?: string;
  role: UserRole;
  department?: string;
  rollNumber?: string;
  academicYear?: string;
  specialization?: string;
  isActive: boolean;
  createdAt: number;
  updatedAt: number;
}
