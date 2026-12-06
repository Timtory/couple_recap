export type Me = {
  id: string;
  loginId: string;
  displayName: string;
  nickname: string | null;
  coupleId: string | null;
  csrfToken: string;
};

export type Member = {
  userId: string;
  nickname: string;
  displayName: string;
};

export type Couple = {
  id: string;
  displayName: string | null;
  relationshipStartedOn: string | null;
  daysTogether: number | null;
  daysUntilStart: number | null;
  timezone: string;
  hasProfileImage: boolean;
  members: Member[];
};

export type Upcoming = {
  source: "SYSTEM" | "CUSTOM";
  kind: string;
  title: string;
  occursOn: string;
  daysUntil: number;
  id: string | null;
};

export type Anniversary = {
  id: string;
  kind: "BIRTHDAY" | "CUSTOM";
  title: string;
  recurrence: "YEARLY" | "ONCE";
  month: number | null;
  day: number | null;
  occursOn: string | null;
  subjectUserId: string | null;
  notifyEnabled: boolean;
};

export type ApiError = Error & {
  code?: string;
  fields?: { name: string; message: string }[];
};
