import type { PolicyDecision } from "./types.js";

export interface PolicyRuleResult {
  decision: PolicyDecision;
  reason: string;
}

export interface FirewallConfig {
  deniedPackages: string[];
  deniedPackagePrefixes: string[];
  approvalTools: string[];
  sensitiveButtonKeywords: string[];
}

export const DEFAULT_FIREWALL_CONFIG: FirewallConfig = {
  deniedPackages: [
    "com.onepassword.android",
    "com.x8bit.bitwarden",
    "com.dashlane",
    "com.lastpass.lpandroid",
    "com.google.android.apps.authenticator2",
    "com.authy.authy",
    "com.duosecurity.duomobile",
    "com.azure.authenticator",
    "com.chase.sig.android",
    "com.wf.wellsfargomobile",
    "com.infonow.bofa",
    "com.citi.citimobile",
    "com.americanexpress.android.acctsvcs.us",
    "com.squareup.cash",
    "com.venmo",
    "com.paypal.android.p2pmobile",
    "com.coinbase.android",
    "com.android.vending.billing"
  ],
  deniedPackagePrefixes: [
    "com.android.settings.password",
    "com.android.settings.biometrics",
    "com.google.android.gms.auth"
  ],
  approvalTools: [
    "phone_notifications_reply",
    "phone_clipboard_get"
  ],
  sensitiveButtonKeywords: [
    "pay",
    "transfer",
    "send money",
    "confirm purchase",
    "place order",
    "delete account",
    "factory reset",
    "uninstall"
  ]
};

export class PolicyFirewall {
  private readonly config: FirewallConfig;

  constructor(config: Partial<FirewallConfig> = {}) {
    this.config = {
      deniedPackages: config.deniedPackages ?? DEFAULT_FIREWALL_CONFIG.deniedPackages,
      deniedPackagePrefixes:
        config.deniedPackagePrefixes ?? DEFAULT_FIREWALL_CONFIG.deniedPackagePrefixes,
      approvalTools: config.approvalTools ?? DEFAULT_FIREWALL_CONFIG.approvalTools,
      sensitiveButtonKeywords:
        config.sensitiveButtonKeywords ?? DEFAULT_FIREWALL_CONFIG.sensitiveButtonKeywords
    };
  }

  isPackageDenied(packageName: string | null | undefined): boolean {
    if (!packageName) return false;
    const pkg = packageName.toLowerCase();
    if (this.config.deniedPackages.some((d) => d.toLowerCase() === pkg)) {
      return true;
    }
    return this.config.deniedPackagePrefixes.some((prefix) =>
      pkg.startsWith(prefix.toLowerCase())
    );
  }

  evaluate(params: {
    tool: string;
    targetPackage?: string | null;
    targetLabel?: string | null;
    approvedByUser?: boolean;
  }): PolicyRuleResult {
    if (this.isPackageDenied(params.targetPackage)) {
      return {
        decision: "deny",
        reason: `Package "${params.targetPackage}" is blocked by the default AI security firewall.`
      };
    }

    if (params.targetLabel) {
      const lower = params.targetLabel.toLowerCase();
      const matched = this.config.sensitiveButtonKeywords.find((kw) =>
        lower.includes(kw.toLowerCase())
      );
      if (matched && !params.approvedByUser) {
        return {
          decision: "approve",
          reason: `Action targets sensitive control matching "${matched}"; explicit user approval is required.`
        };
      }
    }

    if (this.config.approvalTools.includes(params.tool) && !params.approvedByUser) {
      return {
        decision: "approve",
        reason: `Tool "${params.tool}" requires explicit user approval via the on-device Fluid Pill.`
      };
    }

    return {
      decision: "allow",
      reason: "Permitted by policy firewall."
    };
  }
}
