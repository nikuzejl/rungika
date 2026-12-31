import { RECIPIENT_BANKS } from 'src/app/helpers/recipient-banks'
import { Component, OnInit } from '@angular/core'
import { FormControl, FormGroup, Validators } from '@angular/forms'
import { AuthService } from 'src/app/services/auth.service'
import { TransactionService } from 'src/app/services/transaction.service'
import { Router } from '@angular/router'
import { DESTINATION_PHONE_CODES, PHONE_COUNTRY_CODES, SUPPORTED_PHONE_CODES } from 'src/app/helpers/phone-country-codes'

@Component({
    selector: 'app-recipient-details',
    templateUrl: './recipient-details.component.html',
    styleUrls: ['./recipient-details.component.css'],
    standalone: false
})
export class RecipientDetailsComponent implements OnInit {
  readonly banks = RECIPIENT_BANKS

  currentStep: 'sender' | 'receiver' = 'sender'
  isSummaryVisible = false
  loggedIn = false
  countryCodes = PHONE_COUNTRY_CODES
  receiverCodeLocked = false
  senderForm!: FormGroup
  receiverForm!: FormGroup
  errorMessage = ''
  transactionDetails!: FormGroup

  constructor(
    private transactionService: TransactionService,
    private authService: AuthService,
    private router: Router) {
      this.transactionDetails = this.transactionService.getTransactionDetails()
    }

  ngOnInit() {
    if (this.transactionService.getTransactionDetails() == null) {
      this.router.navigate(['/home'])
      return
    }

    this.createForms()
    this.applyReceiverPhoneCodeRestriction()
    this.loggedIn = this.authService.credentials.loggedIn

    const repeat = this.transactionService.repeat
    this.transactionService.repeat = null
    if (this.loggedIn && repeat) {
      const phone = this.splitPhoneNumber(repeat.recipientPhone)
      this.receiverForm.patchValue({
        firstName: repeat.recipientFirstName,
        lastName: repeat.recipientLastName,
        phone: phone.countryCode === this.receiverForm.getRawValue().receiverPhoneCountryCode ? phone.localPhone : ''
      })
    }

    if (this.loggedIn) {
      const phoneParts = this.splitPhoneNumber(this.authService.credentials.phone)
      this.senderForm.get('lastName')!.setValue(this.authService.credentials.lastName)
      this.senderForm.get('firstName')!.setValue(this.authService.credentials.firstName)
      this.senderForm.get('email')!.setValue(this.authService.credentials.email)
      this.senderForm.get('senderPhoneCountryCode')!.setValue(phoneParts.countryCode)
      this.senderForm.get('phone')!.setValue(phoneParts.localPhone)
      this.currentStep = 'receiver'
    }
  }

  private applyReceiverPhoneCodeRestriction() {
    const destinationCountry = this.transactionDetails.value.destinationCountry
    const mappedCode = DESTINATION_PHONE_CODES[destinationCountry]
    const receiverCodeControl = this.receiverForm.get('receiverPhoneCountryCode')

    if (!receiverCodeControl) {
      return
    }

    if (mappedCode) {
      receiverCodeControl.setValue(mappedCode)
      receiverCodeControl.disable({ emitEvent: false })
      this.receiverCodeLocked = true
      return
    }

    receiverCodeControl.enable({ emitEvent: false })
    this.receiverCodeLocked = false
  }

  createForms() {
    this.senderForm = new FormGroup({
      firstName: new FormControl('', [Validators.required, Validators.pattern(/.*\S.*/)]),
      lastName: new FormControl('', [Validators.required, Validators.pattern(/.*\S.*/)]),
      email: new FormControl('', [Validators.required, Validators.email]),
      senderPhoneCountryCode: new FormControl('+1', Validators.required),
      phone: new FormControl('', [Validators.required, Validators.pattern('^[0-9]*$')]),
    })

    this.receiverForm = new FormGroup({
      firstName: new FormControl('', [Validators.required, Validators.pattern(/.*\S.*/)]),
      lastName: new FormControl('', [Validators.required, Validators.pattern(/.*\S.*/)]),
      receiverPhoneCountryCode: new FormControl('+1', Validators.required),
      phone: new FormControl('', [Validators.required, Validators.pattern('^[0-9]*$')]),
      recipientAccountNumber: new FormControl('', this.isBankTransfer() ? [
        Validators.required, Validators.minLength(4), Validators.pattern(/^[A-Za-z0-9]+$/)
      ] : [])
    })
  }

  continue() {
    if (!this.formValid()) return
    if (this.currentStep === 'sender') {
      this.currentStep = 'receiver'
    } else {
      this.isSummaryVisible = true
    }
  }

  private splitPhoneNumber(phone: string): { countryCode: string; localPhone: string } {
    const value = (phone || '').trim()
    if (!value) {
      return { countryCode: '+1', localPhone: '' }
    }

    const matchedCode = SUPPORTED_PHONE_CODES.find(code => value.startsWith(code))

    if (matchedCode) {
      return {
        countryCode: matchedCode,
        localPhone: value.substring(matchedCode.length)
      }
    }

    return { countryCode: '+1', localPhone: value.replace(/^\+/, '') }
  }

  isBankTransfer(): boolean {
    return this.transactionDetails?.value?.receiveMethod === 'Bank Transfer'
  }

  formValid() {
    if (this.currentStep === 'sender') {
      return this.senderForm.valid
    }

    if (this.currentStep === 'receiver') {
      return this.receiverForm.valid && this.transactionDetails.valid
    }

    return false
  }
}
